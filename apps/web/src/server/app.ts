import Fastify, { type FastifyInstance, type FastifyReply, type FastifyRequest, type HTTPMethods } from 'fastify';
import cookie from '@fastify/cookie';
import helmet from '@fastify/helmet';
import fastifyStatic from '@fastify/static';
import swagger from '@fastify/swagger';
import { serializerCompiler, validatorCompiler, jsonSchemaTransform } from 'fastify-type-provider-zod';
import { z } from 'zod';
import { existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';
import { createHash, randomUUID } from 'node:crypto';
import * as dto from '../shared/schemas.js';
import { type Config, loadConfig, insecureLoopback } from './config.js';
import { SqlRepository, type Repository, type Unit, type Row } from './database.js';
import { Authentication, type Actor, type WebSessionResult } from './auth.js';
import { AppKeyCache, appKeyDto, type KeyRecord } from './app-keys.js';
import { ApiError, fail } from './errors.js';
import { Services, clubDto, membershipDto, wodDto, precondition } from './services.js';
import { exportAccount, deleteAccount } from './privacy.js';
import { libraryMetadata, importLibrary } from './library.js';
import { canonicalLibrary, validateWorkout } from './workouts.js';
import type { IncomingMessage, ServerResponse } from 'node:http';

export interface AppOptions { repository?: Repository; appKeyCache?: AppKeyCache; publicDir?: string; exposeOpenApi?: boolean }
type Context = { unit: Unit; actor: Actor; params: Row; body: Row; query: Row; request: FastifyRequest; reply: FastifyReply; match: string | undefined; afterCommit: ((() => void | Promise<void>))[] };
const empty = z.strictObject({});
const resetResponse = z.strictObject({ temporaryPassword: z.string() });
const secureCookie = '__Secure-otplus-session';
export const defaultPublicDirectory = (moduleUrl = import.meta.url): string =>
  fileURLToPath(new URL(moduleUrl.endsWith('.ts') ? '../../dist/public' : '../public', moduleUrl));
function requestBoundary(url: string, routeUrl?: string) {
  const path = url.split('?')[0]!;
  const prefix = path.split('/').slice(0, 4).join('/');
  // Decode ASCII namespace escapes even if a later URL component is malformed.
  const decodedPrefix = prefix.replace(/%([0-9a-f]{2})/gi, (_escape, hex: string) => String.fromCharCode(Number.parseInt(hex, 16)));
  const transportFor = (value: string): 'app' | 'web' | undefined => {
    const transport = /^\/api\/(app|web)\/v1(?:\/|$)/.exec(value)?.[1];
    return transport === 'app' || transport === 'web' ? transport : undefined;
  };
  const transport = transportFor(routeUrl ?? '') ?? transportFor(decodedPrefix);
  if (transport && prefix !== `/api/${transport}/v1`) fail(400, 'NON_CANONICAL_API_PATH');
  return { path, transport, api: Boolean(routeUrl?.startsWith('/api/')) || /^\/api(?:\/|$)/.test(decodedPrefix) };
}
export async function createApp(config: Config = loadConfig(), options: AppOptions = {}): Promise<FastifyInstance> {
  const repository = options.repository ?? new SqlRepository(config);
  const auth = new Authentication(config, repository);
  const appKeys = options.appKeyCache ?? new AppKeyCache(config, repository);
  function routerError(_path: string, request: IncomingMessage, reply: ServerResponse): void {
    void (async () => {
      let problem = new ApiError(400, 'VALIDATION_FAILED');
      try {
        const boundary = requestBoundary(request.url ?? '');
        if (boundary.transport === 'app') {
          const key = request.headers['x-ot-app-key'], version = request.headers['x-ot-app-version'];
          await appKeys.validate(typeof key === 'string' ? key : undefined, typeof version === 'string' ? version : undefined, false);
        }
      } catch (error) { problem = error instanceof ApiError ? error : new ApiError(500, 'INTERNAL_ERROR'); }
      reply.writeHead(problem.status, { 'Content-Type': 'application/problem+json', 'Cache-Control': 'private, no-store',
        'X-Content-Type-Options': 'nosniff' });
      reply.end(JSON.stringify({ type: `urn:opentraining:problem:${problem.code.toLowerCase()}`, title: problem.code,
        status: problem.status, code: problem.code, traceId: randomUUID(), ...(problem.retryable ? { retryable: true } : {}) }));
    })();
  }
  const app = Fastify({ logger: false, trustProxy: false, bodyLimit: 512 * 1024,
    requestIdHeader: false, genReqId: () => randomUUID(), ajv: { customOptions: { removeAdditional: false } },
    routerOptions: { onBadUrl: routerError, onMaxParamLength: routerError } });
  const services = new Services(auth);
  const cookieName = insecureLoopback(config) ? 'otplus-dev-session' : secureCookie;
  const publicDir = options.publicDir ?? defaultPublicDirectory();
  app.setValidatorCompiler(validatorCompiler);
  app.setSerializerCompiler(serializerCompiler);
  await app.register(cookie);
  await app.register(helmet, {
    contentSecurityPolicy: { directives: { defaultSrc: ["'self'"], scriptSrc: ["'self'"], styleSrc: ["'self'"],
      imgSrc: ["'self'", 'blob:', 'data:'], fontSrc: ["'self'"], connectSrc: ["'self'"],
      objectSrc: ["'none'"], baseUri: ["'self'"], frameAncestors: ["'none'"], formAction: ["'self'"],
      upgradeInsecureRequests: config.nodeEnv === 'production' ? [] : null } },
    referrerPolicy: { policy: 'no-referrer' },
    hsts: config.nodeEnv === 'production' ? { maxAge: 31536000, includeSubDomains: true } : false,
  });
  await app.register(swagger, {
    openapi: { info: { title: 'OpenTraining+ same-origin API', version: config.version },
      servers: [{ url: config.publicOrigin ?? '/', description: 'Same-origin SPA/API server' }],
      security: [],
      components: { securitySchemes: {
        bearerAuth: { type: 'http', scheme: 'bearer', bearerFormat: 'JWT' },
        appKey: { type: 'apiKey', in: 'header', name: 'X-OT-App-Key' },
        webSession: { type: 'apiKey', in: 'cookie', name: secureCookie },
        csrfToken: { type: 'apiKey', in: 'header', name: 'X-CSRF-Token' },
      } } },
    transform: jsonSchemaTransform,
  });
  app.addHook('onRequest', async (request, reply) => {
    const boundary = requestBoundary(request.url, request.routeOptions.url);
    if (boundary.api) {
      reply.header('Cache-Control', 'private, no-store');
      if (boundary.transport === 'app') {
        const header = (name: string) => typeof request.headers[name] === 'string' ? request.headers[name] : undefined;
        const status = request.routeOptions.url === '/api/app/v1/status' || boundary.path === '/api/app/v1/status';
        const id = await appKeys.validate(header('x-ot-app-key'), header('x-ot-app-version'), status);
        if (!status) await appKeys.recordUse(id);
      }
      if (boundary.transport === 'web' && !['GET', 'HEAD', 'OPTIONS'].includes(request.method)) {
        if (!config.publicOrigin || request.headers.origin !== config.publicOrigin) fail(403, 'ORIGIN_NOT_ALLOWED');
      }
    }
  });
  app.addHook('onClose', async () => repository.close());
  app.setErrorHandler((error, request, reply) => {
    const known = error as { validation?: unknown; statusCode?: number };
    const api = error instanceof ApiError ? error :
      (known.validation || known.statusCode === 400 || known.statusCode === 413) ?
        new ApiError(Number(known.statusCode ?? 400), 'VALIDATION_FAILED') : new ApiError(500, 'INTERNAL_ERROR');
    reply.code(api.status).type('application/problem+json').header('Cache-Control', 'private, no-store').send({
      type: `urn:opentraining:problem:${api.code.toLowerCase()}`, title: api.code, status: api.status,
      code: api.code, traceId: request.id, ...(api.retryable ? { retryable: true } : {}),
    });
  });
  const responses = (success: z.ZodType, status = 200) => ({
    [status]: success, 400: dto.problemSchema, 401: dto.problemSchema, 403: dto.problemSchema, 404: dto.problemSchema,
    409: dto.problemSchema, 412: dto.problemSchema, 426: dto.problemSchema, 428: dto.problemSchema, 429: dto.problemSchema,
    503: dto.problemSchema, 500: dto.problemSchema,
  });
  const cookieOptions = { path: '/api/web/v1', httpOnly: true, secure: !insecureLoopback(config), sameSite: 'strict' as const };
  function webSessionResponse(reply: FastifyReply, result: WebSessionResult) {
    reply.setCookie(cookieName, result.sessionToken, { ...cookieOptions, maxAge: 12 * 3600 });
    return { user: result.user, csrfToken: result.csrfToken };
  }
  function webToken(request: FastifyRequest): string {
    const token = request.cookies[cookieName];
    if (!token || !/^[A-Za-z0-9_-]{43}$/.test(token)) fail(401, 'AUTHENTICATION_REQUIRED');
    return token;
  }
  function cached(request: FastifyRequest, reply: FastifyReply, value: unknown, version?: string): boolean {
    const tag = `"${version ?? createHash('sha256').update(JSON.stringify(value)).digest('base64')}"`;
    reply.header('ETag', tag);
    const incoming = request.headers['if-none-match'];
    if (incoming && (incoming === '*' || incoming.split(',').map(item => item.trim().replace(/^W\//, '')).includes(tag))) {
      reply.code(304).send(); return true;
    }
    return false;
  }
  function route(method: HTTPMethods, path: string, schema: {
    params?: z.ZodType; body?: z.ZodType; query?: z.ZodType; response?: z.ZodType;
    status?: number; forced?: boolean; conditional?: boolean; web?: boolean;
  }, handle: (context: Context) => Promise<unknown>) {
    const status = schema.status ?? 200;
    const web = schema.web ?? /^\/(admin|owner|library)(\/|$)/.test(path);
    const unsafe = !['GET', 'HEAD', 'OPTIONS'].includes(method);
    app.route({
      method, url: `/api/${web ? 'web' : 'app'}/v1${path}`,
      schema: { params: schema.params ?? empty, querystring: schema.query ?? empty,
        operationId: `${web ? 'web' : 'app'}_${method.toLowerCase()}_${path.replace(/^\//, '').replace(/[:/-]/g, '_')}`,
        summary: `${method} ${path}`,
        ...(schema.body ? { body: schema.body } : {}), security: web ?
          [{ webSession: [], ...(unsafe ? { csrfToken: [] } : {}) }] : [{ appKey: [], bearerAuth: [] }],
        response: responses(schema.response ?? z.unknown(), status) },
      handler: async (request, reply) => {
        const claims = web ? undefined : await auth.claims(request.headers.authorization);
        const token = web ? webToken(request) : undefined;
        const csrf = web && unsafe ? request.headers['x-csrf-token'] : undefined;
        if (web && unsafe && typeof csrf !== 'string') fail(403, 'CSRF_INVALID');
        const afterCommit: Context['afterCommit'] = [];
        const result = await repository.transaction(async unit => {
          const actor = web ? await auth.authorizeWeb(unit, token!, Boolean(schema.forced), csrf as string | undefined) :
            await auth.authorize(unit, claims!, schema.forced);
          if (web && actor.user.role === 'MEMBER' && !['/me', '/me/export', '/library/metadata', '/auth/change-password', '/auth/logout'].includes(path))
            fail(403, 'FORBIDDEN');
          return handle({ unit, actor, params: request.params as Row, body: (request.body ?? {}) as Row,
            query: request.query as Row, request, reply, match: request.headers['if-match'], afterCommit });
        });
        if (web) reply.setCookie(cookieName, token!, { ...cookieOptions, maxAge: 12 * 3600 });
        for (const action of afterCommit) await action();
        if (reply.sent) return;
        if (status === 204) return reply.code(204).send();
        if (schema.conditional && cached(request, reply, result, (result as { version?: string })?.version)) return;
        const version = (result as { version?: string })?.version;
        if (version) reply.header('ETag', `"${version}"`);
        return reply.code(status).send(result);
      },
    });
  }
  app.get('/api/app/v1/status', { schema: { operationId: 'app_get_status', summary: 'Read cached Android platform status', response: responses(dto.statusSchema), querystring: empty,
    security: [{ appKey: [] }] } }, async () => ({
    status: 'ok' as const, version: config.version, ...appKeys.statusSettings, serverTime: new Date().toISOString(),
  }));
  app.post('/api/app/v1/auth/register', { schema: { operationId: 'app_post_auth_register', summary: 'Register an Android member', body: dto.registerSchema, security: [{ appKey: [] }], response: responses(dto.authResultSchema, 201) } }, async (request, reply) => {
    const result = await auth.register(request.body as z.infer<typeof dto.registerSchema>, request.ip);
    return reply.code(201).send(result);
  });
  app.post('/api/app/v1/auth/login', { schema: { operationId: 'app_post_auth_login', summary: 'Sign in on Android', body: dto.loginSchema, security: [{ appKey: [] }], response: responses(dto.authResultSchema) } }, async request => {
    return auth.login(request.body as z.infer<typeof dto.loginSchema>, request.ip);
  });
  app.post('/api/app/v1/auth/refresh', { schema: { operationId: 'app_post_auth_refresh', summary: 'Rotate an Android refresh token', body: dto.refreshSchema, security: [{ appKey: [] }], response: responses(dto.authResultSchema) } }, async request => {
    const token = (request.body as z.infer<typeof dto.refreshSchema>).refreshToken;
    if (!token) fail(401, 'INVALID_CREDENTIALS');
    return auth.refresh(token);
  });
  app.post('/api/app/v1/auth/logout', { schema: { operationId: 'app_post_auth_logout', summary: 'Revoke an Android refresh family', body: dto.refreshSchema, security: [{ appKey: [] }], response: responses(z.null(), 204) } }, async (request, reply) => {
    await auth.logout((request.body as z.infer<typeof dto.refreshSchema>).refreshToken);
    return reply.code(204).send();
  });
  route('POST', '/auth/change-password', { body: dto.changePasswordSchema, response: dto.authResultSchema, forced: true }, async c => {
    return auth.changePassword(c.unit, c.actor, c.body.currentPassword, c.body.newPassword);
  });
  app.post('/api/web/v1/auth/login', { schema: { operationId: 'web_post_auth_login', summary: 'Start a web cookie session',
    security: [], body: dto.loginSchema, response: responses(dto.webAuthResultSchema) } }, async (request, reply) =>
    webSessionResponse(reply, await auth.login(request.body as z.infer<typeof dto.loginSchema>, request.ip, true)));
  route('POST', '/auth/change-password', { web: true, body: dto.changePasswordSchema, response: dto.webAuthResultSchema, forced: true }, async c => {
    const result = await auth.changePassword(c.unit, c.actor, c.body.currentPassword, c.body.newPassword, true);
    c.afterCommit.push(() => { webSessionResponse(c.reply, result); });
    return { user: result.user, csrfToken: result.csrfToken };
  });
  route('POST', '/auth/logout', { web: true, body: empty, forced: true, status: 204 }, async c => {
    await c.unit.query('UPDATE dbo.WebSessions SET revokedAt=SYSUTCDATETIME() WHERE tokenHash=@hash',
      { hash: Buffer.from(c.actor.sessionId, 'hex') });
    c.afterCommit.push(() => { c.reply.clearCookie(cookieName, cookieOptions); });
  });
  route('GET', '/me', { web: true, response: dto.webMeSchema, forced: true },
    async c => ({ ...await services.me(c.unit, c.actor), csrfToken: c.actor.csrfToken }));
  route('GET', '/me', { response: dto.meSchema, forced: true }, c => services.me(c.unit, c.actor));
  route('PUT', '/me/favourite-club', { body: z.strictObject({ clubId: dto.idSchema.nullable() }), response: dto.meSchema },
    c => services.favourite(c.unit, c.actor, c.body.clubId, c.match));

  const metadataSchema = z.strictObject({ version: z.string(), workoutCount: z.number().int(), movementCount: z.number().int(), sourceHash: z.string().regex(/^[a-f0-9]{64}$/), updatedAt: z.iso.datetime() });
  const exportSchema = z.strictObject({ exportedAt: z.iso.datetime(), user: dto.userSchema, account: z.record(z.string(), z.unknown()),
    memberships: z.array(dto.membershipSchema), ownedClubs: z.array(dto.clubSchema), sessions: z.array(z.record(z.string(), z.unknown())),
    webSessions: z.array(z.record(z.string(), z.unknown())), refreshTokens: z.array(z.record(z.string(), z.unknown())), auditEvents: z.array(z.record(z.string(), z.unknown())) });
  for (const web of [false, true]) {
    route('GET', '/me/export', { web, forced: true, response: exportSchema }, async c => {
      c.reply.header('Content-Disposition', 'attachment; filename="opentraining-personal-data.json"');
      return exportAccount(c.unit, c.actor);
    });
    route('DELETE', '/me', { web, forced: true, status: 204, body: z.strictObject({ confirmation: z.literal('DELETE') }) }, async c => {
      await deleteAccount(c.unit, c.actor, c.match);
      if (web) c.afterCommit.push(() => { c.reply.clearCookie(cookieName, cookieOptions); });
    });
    route('GET', '/library/metadata', { web, response: metadataSchema }, c => libraryMetadata(c.unit));
  }
  route('POST', '/admin/library/import', { body: empty, response: metadataSchema }, async c => {
    services.admin(c.actor); return importLibrary(c.unit);
  });
  route('GET', '/admin/wods/pending', { response: dto.listSchema(dto.wodSchema) }, async c => {
    services.admin(c.actor);
    return { items: (await c.unit.query("SELECT TOP(100) * FROM dbo.Wods WHERE status='DRAFT' ORDER BY date,id")).map(wodDto), nextCursor: null };
  });
  route('POST', '/admin/wods/approve', { body: z.strictObject({ items: z.array(z.strictObject({ id: dto.idSchema, version: z.string() })).min(1).max(100)
    .refine(items => new Set(items.map(item => item.id)).size === items.length) }), response: z.strictObject({ approved: z.number().int() }) }, async c => {
    services.admin(c.actor);
    for (const item of c.body.items as { id: string; version: string }[]) {
      const [row] = await c.unit.query('SELECT * FROM dbo.Wods WITH(UPDLOCK,HOLDLOCK) WHERE id=@id', { id: item.id });
      if (!row) fail(404, 'NOT_FOUND');
      precondition(row, '"' + item.version + '"');
      if (row.status !== 'DRAFT') fail(409, 'INVALID_WORKOUT_STATE');
      validateWorkout(dto.workoutSchema.parse(JSON.parse(row.workout)));
      await c.unit.query("UPDATE dbo.Wods SET status='PUBLISHED',publishAt=NULL WHERE id=@id", { id: item.id });
    }
    return { approved: c.body.items.length };
  });
  route('GET', '/clubs', { query: dto.directoryQuerySchema, response: dto.listSchema(dto.clubSchema) },
    c => services.directory(c.unit, c.actor, c.query as z.infer<typeof dto.directoryQuerySchema>));
  route('GET', '/clubs/:id', { params: dto.idParamsSchema, response: dto.clubSchema, conditional: true },
    async c => clubDto(await services.accessible(c.unit, c.actor, c.params.id)));
  for (const web of [false, true]) route('GET', '/clubs/:id/logo', { web, params: dto.idParamsSchema, response: z.unknown() }, async c => {
    const club = await services.accessible(c.unit, c.actor, c.params.id);
    if (!club.logo) fail(404, 'NOT_FOUND');
    if (cached(c.request, c.reply, null, clubDto(club).version)) return;
    c.reply.header('Cache-Control', 'private, no-cache').type('image/webp').send(club.logo);
  });
  route('GET', '/clubs/:id/handle-availability', { params: dto.idParamsSchema,
    query: z.strictObject({ handle: dto.handleSchema }),
    response: z.strictObject({ available: z.boolean(), normalizedHandle: z.string(), reason: z.string().nullable() }) },
  async c => {
    const result = await services.availability(c.unit, c.actor, c.params.id, c.query.handle);
    return { available: result.available, normalizedHandle: result.normalizedUsername, reason: result.reason ? 'HANDLE_TAKEN' : null };
  });
  route('POST', '/clubs/:id/membership-requests', { params: dto.idParamsSchema, status: 201,
    body: z.strictObject({ handle: dto.handleSchema, message: z.string().max(1000).optional() }), response: dto.membershipSchema },
  c => services.request(c.unit, c.actor, c.params.id, { username: c.body.handle, ...(c.body.message ? { message: c.body.message } : {}) }));
  route('GET', '/me/memberships', { response: dto.listSchema(dto.membershipSchema) }, async c => ({
    items: (await c.unit.query("SELECT * FROM dbo.Memberships WHERE userId=@uid ORDER BY createdAt,id",
      { uid: c.actor.user.id })).map(membershipDto), nextCursor: null,
  }));
  route('DELETE', '/me/memberships/:clubId', { params: z.strictObject({ clubId: dto.idSchema }), status: 204 },
    c => services.leave(c.unit, c.actor, c.params.clubId, c.match));
  route('GET', '/clubs/:id/wods', { params: dto.idParamsSchema, query: dto.dateQuerySchema, response: dto.listSchema(dto.wodSchema), conditional: true },
    c => services.wods(c.unit, c.actor, c.params.id, c.query as z.infer<typeof dto.dateQuerySchema>));
  route('GET', '/me/wods/today', { response: dto.todaySchema, conditional: true }, c => services.today(c.unit, c.actor));
  route('GET', '/owner/clubs', { response: dto.listSchema(dto.clubSchema) }, c => services.ownedClubs(c.unit, c.actor));
  route('GET', '/library/workouts', { query: z.strictObject({
    query: z.string().max(100).optional(), cursor: z.string().max(128).optional(),
    limit: z.coerce.number().int().min(1).max(150).default(150),
  }), response: dto.listSchema(dto.workoutSchema) },
    c => {
      const query = c.query as { query?: string; cursor?: string; limit: number };
      const items = canonicalLibrary.workouts.filter(item => !query.query || item.name.toLowerCase().includes(query.query.toLowerCase()));
      const start = query.cursor ? items.findIndex(item => item.id === query.cursor) + 1 : 0;
      if (query.cursor && start === 0) fail(400, 'VALIDATION_FAILED');
      const page = items.slice(start, start + query.limit);
      return Promise.resolve({ items: page, nextCursor: start + query.limit < items.length ? page.at(-1)!.id : null });
    });
  route('GET', '/owner/clubs/:id/requests', { params: dto.idParamsSchema, query: dto.directoryQuerySchema, response: dto.listSchema(dto.membershipSchema) },
    c => services.members(c.unit, c.actor, c.params.id, c.query as z.infer<typeof dto.directoryQuerySchema>, true));
  route('POST', '/owner/requests/:id/approve', { params: dto.idParamsSchema, body: empty, response: dto.membershipSchema },
    c => services.decide(c.unit, c.actor, c.params.id, true, c.match));
  route('POST', '/owner/requests/:id/reject', { params: dto.idParamsSchema, body: z.strictObject({ reason: z.string().max(1000).optional() }), response: dto.membershipSchema },
    c => services.decide(c.unit, c.actor, c.params.id, false, c.match));
  route('GET', '/owner/clubs/:id/members', { params: dto.idParamsSchema, query: dto.directoryQuerySchema, response: dto.listSchema(dto.membershipSchema) },
    c => services.members(c.unit, c.actor, c.params.id, c.query as z.infer<typeof dto.directoryQuerySchema>, false));
  route('DELETE', '/owner/clubs/:id/members/:userId', { params: dto.memberParamsSchema, status: 204 },
    c => services.remove(c.unit, c.actor, c.params.id, c.params.userId, c.match));
  route('POST', '/owner/clubs/:id/members/:userId/reset-password', { params: dto.memberParamsSchema, body: empty, response: resetResponse },
    c => services.resetMember(c.unit, c.actor, c.params.id, c.params.userId, c.match));
  route('GET', '/owner/clubs/:id/wods', { params: dto.idParamsSchema, query: dto.dateQuerySchema, response: dto.listSchema(dto.wodSchema), conditional: true },
    c => services.wods(c.unit, c.actor, c.params.id, c.query as z.infer<typeof dto.dateQuerySchema>, true));
  route('POST', '/owner/clubs/:id/wods', { params: dto.idParamsSchema, body: dto.wodWriteSchema, response: dto.wodSchema, status: 201 },
    c => services.writeWod(c.unit, c.actor, c.params.id, undefined, c.body as dto.WodWrite));
  route('PUT', '/owner/wods/:id', { params: dto.idParamsSchema, body: dto.wodWriteSchema, response: dto.wodSchema },
    c => services.writeWod(c.unit, c.actor, undefined, c.params.id, c.body as dto.WodWrite, c.match));
  route('DELETE', '/owner/wods/:id', { params: dto.idParamsSchema, status: 204 },
    c => services.mutateWod(c.unit, c.actor, c.params.id, false, undefined, c.match));
  route('POST', '/owner/wods/:id/publish', { params: dto.idParamsSchema,
    body: z.strictObject({ publishAt: z.iso.datetime({ offset: true }).nullable().optional() }), response: dto.wodSchema },
  c => services.mutateWod(c.unit, c.actor, c.params.id, true, c.body.publishAt, c.match));
  route('POST', '/owner/wods/:id/duplicate', { params: dto.idParamsSchema, body: dto.wodDuplicateSchema,
    response: dto.wodSchema, status: 201 },
  c => services.duplicateWod(c.unit, c.actor, c.params.id, c.body.date, c.match));
  route('POST', '/owner/clubs/:id/wods/copy-week', { params: dto.idParamsSchema, body: dto.wodCopyWeekSchema,
    response: dto.listSchema(dto.wodSchema) },
  c => services.copyWeek(c.unit, c.actor, c.params.id, dto.wodCopyWeekSchema.parse(c.body)));
  route('PUT', '/owner/clubs/:id/logo', { params: dto.idParamsSchema,
    body: z.strictObject({ webpBase64: z.string().max(136536) }), response: dto.clubSchema },
  c => services.logo(c.unit, c.actor, c.params.id, c.body.webpBase64, c.match));
  route('PATCH', '/owner/clubs/:id', { params: dto.idParamsSchema,
    body: z.strictObject({ description: z.string().max(4000) }), response: dto.clubSchema },
  c => services.patchClub(c.unit, c.actor, c.params.id, c.body, false, c.match));
  route('GET', '/admin/clubs', { query: dto.directoryQuerySchema, response: dto.listSchema(dto.clubSchema) },
    c => services.directory(c.unit, c.actor, c.query as z.infer<typeof dto.directoryQuerySchema>, true));
  route('POST', '/admin/clubs', { body: dto.clubWriteSchema, response: dto.clubSchema, status: 201 },
    c => services.createClub(c.unit, c.actor, c.body));
  route('PATCH', '/admin/clubs/:id', { params: dto.idParamsSchema, body: dto.clubPatchSchema, response: dto.clubSchema },
    c => services.patchClub(c.unit, c.actor, c.params.id, c.body, true, c.match));
  route('GET', '/admin/owners', { query: dto.directoryQuerySchema, response: dto.listSchema(dto.userSchema) },
    c => services.owners(c.unit, c.actor, c.query as z.infer<typeof dto.directoryQuerySchema>));
  route('POST', '/admin/owners', { body: z.strictObject({ username: dto.usernameSchema, displayName: z.string().trim().min(1).max(100) }),
    response: dto.ownerCredentialsSchema, status: 201 },
  c => services.createOwner(c.unit, c.actor, c.body as { username: string; displayName: string }));
  route('POST', '/admin/owners/:id/reset-password', { params: dto.idParamsSchema, body: empty, response: resetResponse },
    c => services.ownerAccount(c.unit, c.actor, c.params.id, undefined, c.match));
  route('PATCH', '/admin/owners/:id', { params: dto.idParamsSchema, body: z.strictObject({ enabled: z.boolean() }), response: dto.userSchema },
    c => services.ownerAccount(c.unit, c.actor, c.params.id, c.body.enabled, c.match));
  route('PUT', '/admin/clubs/:id/owners', { params: dto.idParamsSchema,
    body: z.strictObject({ userIds: z.array(dto.idSchema).max(20).refine(ids => new Set(ids).size === ids.length) }), response: dto.listSchema(dto.userSchema) },
  c => services.assignOwners(c.unit, c.actor, c.params.id, c.body.userIds, c.match));
  route('GET', '/admin/app-keys', { response: dto.listSchema(dto.appKeySchema) }, async c => {
    services.admin(c.actor);
    return { items: (await c.unit.query<KeyRecord>('SELECT * FROM dbo.AppKeys ORDER BY createdAt,id')).map(appKeyDto), nextCursor: null };
  });
  route('POST', '/admin/app-keys', { body: dto.appKeyRegistrationSchema, response: dto.appKeySchema, status: 201 }, async c => {
    services.admin(c.actor);
    const record = await appKeys.register(c.unit, c.body.label, c.body.key);
    c.afterCommit.push(() => { appKeys.publishKey(record); });
    return appKeyDto(record);
  });
  route('POST', '/admin/app-keys/register', { body: dto.appKeyRegistrationSchema, response: dto.appKeySchema, status: 201 }, async c => {
    services.admin(c.actor);
    const record = await appKeys.register(c.unit, c.body.label, c.body.key);
    c.afterCommit.push(() => { appKeys.publishKey(record); });
    return appKeyDto(record);
  });
  route('POST', '/admin/app-keys/:id/revoke', { params: dto.idParamsSchema, body: empty, response: dto.appKeySchema }, async c => {
    services.admin(c.actor);
    const record = await appKeys.revoke(c.unit, c.params.id);
    c.afterCommit.push(() => { appKeys.publishKey(record); });
    return appKeyDto(record);
  });
  route('POST', '/admin/app-keys/refresh', { body: empty, status: 204 }, async c => {
    services.admin(c.actor);
    c.afterCommit.push(() => appKeys.hydrate());
  });
  route('GET', '/admin/status-settings', { response: dto.statusSettingsSchema }, async c => {
    services.admin(c.actor);
    const [row] = await c.unit.query('SELECT minAppVersion,clubsEnabled FROM dbo.StatusSettings WHERE id=1');
    if (!row) fail(503, 'APP_KEY_CACHE_NOT_READY');
    return { minAppVersion: row.minAppVersion, features: { clubs: Boolean(row.clubsEnabled) } };
  });
  route('PUT', '/admin/status-settings', { body: dto.statusSettingsSchema, response: dto.statusSettingsSchema }, async c => {
    services.admin(c.actor);
    const settings = dto.statusSettingsSchema.parse(c.body);
    await c.unit.query('UPDATE dbo.StatusSettings SET minAppVersion=@version,clubsEnabled=@clubs WHERE id=1',
      { version: settings.minAppVersion, clubs: settings.features.clubs });
    c.afterCommit.push(() => { appKeys.publishSettings(settings); });
    return settings;
  });
  if (config.nodeEnv !== 'production' || options.exposeOpenApi) {
    app.get('/api/docs', { schema: { hide: true } }, async () => app.swagger());
  }
  if (existsSync(publicDir)) await app.register(fastifyStatic, {
    root: publicDir, prefix: '/', wildcard: false, index: false,
    setHeaders: (response, path) => {
      const hashed = /[\\/]+assets[\\/]+[^\\/]+[-.][A-Za-z0-9_-]{8,}\.[a-z0-9]+$/i.test(path);
      response.header('Cache-Control', hashed ? 'public, max-age=31536000, immutable' : 'no-cache');
    },
  });
  app.setNotFoundHandler(async (request, reply) => {
    const path = request.url.split('?')[0]!;
    if (path === '/api' || path.startsWith('/api/')) fail(404, 'NOT_FOUND');
    if (request.method === 'GET' && request.headers.accept?.includes('text/html') && !path.split('/').at(-1)?.includes('.')) {
      if (existsSync(join(publicDir, 'index.html'))) return reply.header('Cache-Control', 'no-cache').type('text/html').sendFile('index.html');
      throw new ApiError(503, 'SPA_NOT_BUILT', true);
    }
    fail(404, 'NOT_FOUND');
  });
  await app.ready();
  return app;
}

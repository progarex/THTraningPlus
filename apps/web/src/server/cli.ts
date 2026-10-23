import { randomUUID } from 'node:crypto';
import argon2 from 'argon2';
import { loadConfig } from './config.js';
import { SqlRepository } from './database.js';
import { migrate } from './migrations.js';
import { checkPassword, passwordOptions } from './auth.js';
import { usernameSchema } from '../shared/schemas.js';
import { purgeRetention } from './privacy.js';
import { importLibrary } from './library.js';
import { ApiError } from './errors.js';
import { AppKeyCache } from './app-keys.js';
import { appKeyRegistrationSchema } from '../shared/schemas.js';

async function stdinPassword(): Promise<string> {
  if (process.stdin.isTTY) throw new ApiError(400, 'PIPE_PASSWORD_VIA_STDIN');
  let secret = '';
  for await (const chunk of process.stdin) {
    secret += String(chunk);
    if (secret.length > 512) throw new ApiError(400, 'INVALID_BOOTSTRAP_INPUT');
  }
  return secret.replace(/\r?\n$/, '');
}
let repository: SqlRepository | undefined;
try {
  const command = process.argv[2];
  if (!['migrate', 'create-admin', 'purge-retention', 'import-library', 'register-app-key'].includes(command ?? '')) throw new ApiError(400, 'UNKNOWN_COMMAND');
  const config = loadConfig();
  if (!config.sql) throw new ApiError(503, 'DATABASE_NOT_CONFIGURED');
  repository = new SqlRepository(config);
  if (command === 'migrate') await migrate(repository);
  else if (command === 'purge-retention') await repository.transaction(unit => purgeRetention(unit, config));
  else if (command === 'import-library') await repository.transaction(importLibrary);
  else if (command === 'register-app-key') {
    const registration = appKeyRegistrationSchema.parse({
      label: process.env.OTPLUS_APP_KEY_LABEL, key: process.env.OTPLUS_APP_KEY,
    });
    delete process.env.OTPLUS_APP_KEY;
    const cache = new AppKeyCache(config, repository);
    await repository.transaction(unit => cache.register(unit, registration.label, registration.key));
  }
  else {
    const username = usernameSchema.parse(process.env.OTPLUS_ADMIN_USERNAME);
    const displayName = process.env.OTPLUS_ADMIN_DISPLAY_NAME;
    let password = process.env.OTPLUS_ADMIN_PASSWORD;
    delete process.env.OTPLUS_ADMIN_PASSWORD;
    if (password === undefined && process.argv.includes('--password-stdin')) password = await stdinPassword();
    if (!password || !displayName || displayName.length > 100) throw new ApiError(400, 'BOOTSTRAP_INPUT_REQUIRED');
    checkPassword(password);
    const hash = await argon2.hash(password, passwordOptions);
    password = '';
    await repository.transaction(async unit => {
      const existing = await unit.query(`SELECT id FROM dbo.Users WITH(UPDLOCK,HOLDLOCK) WHERE role='ADMIN'`);
      if (existing.length) throw new ApiError(409, 'ADMIN_ALREADY_EXISTS');
      await unit.query(`INSERT dbo.Users(id,username,displayName,role,passwordHash,mustChangePassword)
        VALUES(@id,@username,@displayName,'ADMIN',@hash,1)`, { id: randomUUID(), username, displayName, hash });
    });
  }
  console.info(JSON.stringify({ code: 'CLI_COMPLETE', command }));
} catch (error) {
  console.error(JSON.stringify({ code: error instanceof ApiError ? error.code : 'CLI_FAILED' }));
  process.exitCode = 1;
} finally {
  await repository?.close().catch(() => {});
}

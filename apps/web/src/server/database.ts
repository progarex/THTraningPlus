import sql from 'mssql';
import type { Config } from './config.js';
import { ApiError } from './errors.js';

export type Params = Record<string, string | number | boolean | Buffer | Date | null | undefined>;
export type Row = Record<string, any>;
export interface Unit {
  query<T extends Row = Row>(statement: string, params?: Params): Promise<T[]>;
}
export interface Repository {
  transaction<T>(work: (unit: Unit) => Promise<T>): Promise<T>;
  close(): Promise<void>;
}
export class SqlRepository implements Repository {
  private connecting: Promise<sql.ConnectionPool> | undefined;
  constructor(private readonly config: Config) {}
  private async pool(): Promise<sql.ConnectionPool> {
    const config = this.config.sql;
    if (!config) throw new ApiError(503, 'DATABASE_NOT_CONFIGURED', true);
    if (!this.connecting) {
      const connection: sql.config = {
        server: config.server, database: config.database, port: config.port,
        pool: { min: 0, max: 4, idleTimeoutMillis: 10000 },
        connectionTimeout: 60000, requestTimeout: 15000,
        options: { encrypt: config.encrypt, trustServerCertificate: config.trustServerCertificate, abortTransactionOnError: true },
        ...(config.authentication === 'password' ? { user: config.user!, password: config.password! }
          : config.authentication === 'access-token'
            ? { authentication: { type: 'azure-active-directory-access-token', options: { token: config.accessToken! } } }
            : { authentication: { type: 'azure-active-directory-msi-app-service', options: config.clientId ? { clientId: config.clientId } : {} } }),
      };
      const pool = new sql.ConnectionPool(connection);
      pool.on('error', () => { /* Query failures are mapped without driver details. */ });
      this.connecting = pool.connect().catch(async () => {
        this.connecting = undefined;
        await pool.close().catch(() => {});
        throw new ApiError(503, 'DEPENDENCY_UNAVAILABLE', true);
      });
    }
    return this.connecting;
  }
  async transaction<T>(work: (unit: Unit) => Promise<T>): Promise<T> {
    const pool = await this.pool();
    const transaction = pool.transaction();
    let begun = false;
    try {
      await transaction.begin(sql.ISOLATION_LEVEL.SERIALIZABLE); begun = true;
      const unit: Unit = {
        query: async <R extends Row>(statement: string, params: Params = {}) => {
          const request = transaction.request();
          for (const [name, value] of Object.entries(params)) {
            if (Buffer.isBuffer(value)) request.input(name, sql.VarBinary(sql.MAX), value);
            else if (value instanceof Date) request.input(name, sql.DateTime2, value);
            else if (typeof value === 'string') request.input(name, sql.NVarChar(sql.MAX), value);
            else request.input(name, value ?? null);
          }
          return (await request.query<R>(statement)).recordset ?? [];
        },
      };
      const result = await work(unit);
      await transaction.commit(); begun = false;
      return result;
    } catch (error) {
      if (begun) await transaction.rollback().catch(() => {});
      if (error instanceof ApiError) throw error;
      const number = (error as { number?: number }).number;
      if (number === 2601 || number === 2627) throw new ApiError(409, 'CONFLICT');
      if (number === 1205 || number === 1222) throw new ApiError(409, 'CONCURRENT_MODIFICATION', true);
      throw new ApiError(503, 'DEPENDENCY_UNAVAILABLE', true);
    }
  }
  async close(): Promise<void> {
    if (this.connecting) await (await this.connecting).close();
    this.connecting = undefined;
  }
}

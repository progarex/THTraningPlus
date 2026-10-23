import sql from 'mssql';
import { setTimeout } from 'node:timers/promises';

const server = process.env.SQL_TEST_SERVER;
const password = process.env.SQL_TEST_PASSWORD;
if (process.env.CI !== 'true' || server !== '127.0.0.1' || !password) {
  throw new Error('This bounded readiness check is only for the isolated loopback CI SQL container. It is not a production health check.');
}
let lastCode = 'CONNECTION_FAILED';
for (let attempt = 0; attempt < 30; attempt++) {
  const pool = new sql.ConnectionPool({
    server,
    port: Number(process.env.SQL_TEST_PORT ?? 1433),
    database: 'master',
    user: process.env.SQL_TEST_USER,
    password,
    connectionTimeout: 2_000,
    requestTimeout: 2_000,
    options: { encrypt: false, trustServerCertificate: true },
    pool: { min: 0, max: 1, idleTimeoutMillis: 1_000 },
  });
  try {
    await pool.connect();
    console.log('Isolated CI SQL container is ready.');
    break;
  } catch (error) {
    if (typeof error.code === 'string' && /^[A-Z_0-9]{1,40}$/.test(error.code)) lastCode = error.code;
    if (attempt === 29) throw new Error(`CI SQL startup deadline exceeded (${lastCode}).`);
    await setTimeout(2_000);
  } finally {
    await pool.close();
  }
}

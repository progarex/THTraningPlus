import { readFile, readdir } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join } from 'node:path';
import { createHash } from 'node:crypto';
import type { Repository } from './database.js';
import { ApiError } from './errors.js';

export function migrationDirectory(): string {
  const artifact = fileURLToPath(new URL('../db', import.meta.url));
  return existsSync(artifact) ? artifact : fileURLToPath(new URL('../../db', import.meta.url));
}
export async function migrate(repository: Repository, directory = migrationDirectory()): Promise<void> {
  const files = (await readdir(directory)).filter(name => /^\d+_[a-z0-9_-]+\.sql$/i.test(name)).sort();
  if (!files.length) throw new ApiError(500, 'MIGRATION_ARTIFACT_MISSING');
  await repository.transaction(async unit => {
    const [lock] = await unit.query(`DECLARE @result int;
      EXEC @result=sys.sp_getapplock @Resource='otplus-schema-migration',@LockMode='Exclusive',@LockOwner='Transaction',@LockTimeout=15000;
      SELECT @result AS result`);
    if (!lock || lock.result < 0) throw new ApiError(409, 'MIGRATION_LOCK_UNAVAILABLE');
    await unit.query(`IF OBJECT_ID('dbo.SchemaMigrations','U') IS NULL
      CREATE TABLE dbo.SchemaMigrations(name nvarchar(200) NOT NULL PRIMARY KEY,checksum char(64) NOT NULL,appliedAt datetime2 NOT NULL DEFAULT SYSUTCDATETIME())`);
    for (const name of files) {
      const text = await readFile(join(directory, name), 'utf8');
      const checksum = createHash('sha256').update(text.replaceAll('\r\n', '\n')).digest('hex');
      const [existing] = await unit.query('SELECT checksum FROM dbo.SchemaMigrations WHERE name=@name', { name });
      if (existing) {
        if (existing.checksum !== checksum) throw new ApiError(500, 'MIGRATION_CHECKSUM_MISMATCH');
        continue;
      }
      for (const batch of text.split(/^\s*GO\s*$/gim).filter(value => value.trim())) await unit.query(batch);
      await unit.query('INSERT dbo.SchemaMigrations(name,checksum) VALUES(@name,@checksum)', { name, checksum });
    }
  });
}

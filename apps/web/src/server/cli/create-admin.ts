process.argv.splice(2, 0, 'create-admin');
await import('../cli.js');

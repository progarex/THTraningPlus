process.on('message', (message) => {
  if (message === 'opentrainingplus:measure' && process.send) {
    process.send({ type: 'opentrainingplus:memory', memory: process.memoryUsage() });
  }
});

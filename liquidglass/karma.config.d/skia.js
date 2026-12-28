// The 2× Compose raster test runs both lenses through 32 dispose/remount cycles.
// Allow for CPU shader execution in headless Chrome. GPU cadence is measured in the gallery.
config.client.mocha = { ...config.client.mocha, timeout: 30000 };

// The app's resources, read by the tests opening the real app: the test server doesn't serve them by itself.
// The ones of the build running the tests: the basePath is <root>/<build dir>/wasm/packages/composeApp-test, the build
// dir being build, or build-isolated for -PisolatedBuild (whose tests mustn't read the continuous build's resources)
const buildDir = require("path").basename(require("path").resolve(config.basePath, "../../.."));
const composeResources = require("path").resolve(
    config.basePath,
    `../../../../composeApp/${buildDir}/kotlin-multiplatform-resources/aggregated-resources/wasmJs/composeResources`
);
config.files.push({ pattern: `${composeResources}/**`, included: false, served: true, watched: false });
config.proxies = { ...config.proxies, "/composeResources/": `/absolute${composeResources}/` };

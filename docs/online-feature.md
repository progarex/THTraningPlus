# Retired external online feature

This compatibility path is retained because unchanged Android source comments
refer here.

The external club/account SPA, APIs, database/deployment projects and legacy
clients are removed from this checkout. See the standalone
[online-platform reconstruction prompt](prompts/RECREATE-ONLINE-PLATFORM.md)
for the latest contracts, schema, security model and historical alternatives.

**Android has not been changed.** Its account/club screens, network classes,
build-time `trainingplus.online` flag and serialized historical club provenance
remain intact. The flag defaults to false. Enabling it requires a separately
rebuilt/configured server and an authorized Android build; the cleanup does
neither. Do not remove historical model fields without compatibility design.

The local product, optional map requests, Health Connect and Play purchases
continue to be documented in the [app guide](APP-GUIDE.md).

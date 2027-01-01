# Changelog

## [13.7.5](https://github.com/bl4ckswordsman/Shizuku/compare/v13.7.4...v13.7.5) (2027-01-01)


### Dependencies

* **deps:** bump the gradle-minor-and-patch group with 2 updates ([6ff34ca](https://github.com/bl4ckswordsman/Shizuku/commit/6ff34ca9c035e1569c6a0f0292e642e205ea3e10))

## [13.7.4](https://github.com/bl4ckswordsman/Shizuku/compare/v13.7.3...v13.7.4) (2026-12-25)


### Bug Fixes

* **adb:** add ADB socket read timeout ([89c1551](https://github.com/bl4ckswordsman/Shizuku/commit/89c1551425cf11f3b7fd79be204d389c4fd75853))
* **adb:** always invoke best-effort tryEnableAdb in AdbStartWorker ([1ccd1c9](https://github.com/bl4ckswordsman/Shizuku/commit/1ccd1c9eaea4ccfae1b95b419e356b35a0b29af6))
* **adb:** bound background start attempts ([44852e8](https://github.com/bl4ckswordsman/Shizuku/commit/44852e84143583531296a36fdf17cfec1dc627c6))
* **adb:** clear progress notification on terminal paths ([616d257](https://github.com/bl4ckswordsman/Shizuku/commit/616d2573c06b293b3994e4d56f89da682487437f))
* **adb:** surface repeated background start failures ([3f9df16](https://github.com/bl4ckswordsman/Shizuku/commit/3f9df16e6f11fcd83ee1796e7cad1e1896b767e4))
* **ui:** use colorOnPrimaryContainer for Snackbar text ([6a74984](https://github.com/bl4ckswordsman/Shizuku/commit/6a7498425cb7e33afc91f86d382b71d0a673befd))

## [13.7.3](https://github.com/bl4ckswordsman/Shizuku/compare/v13.7.2...v13.7.3) (2026-12-23)


### Bug Fixes

* **adb:** handle refused TCP fallback and align release versionName ([53f9d3a](https://github.com/bl4ckswordsman/Shizuku/commit/53f9d3a0ad178e3a43d3730f99c3df84776d0f7e))
* **ui:** use colorOnSurface for Toggle all card text ([93b80cf](https://github.com/bl4ckswordsman/Shizuku/commit/93b80cf6483671acb2cdcbdb6f74b66093d43583))

## [13.7.2](https://github.com/bl4ckswordsman/Shizuku/compare/v13.7.2...v13.7.2) (2026-12-22)


### Bug Fixes

* **a17:** configure release pipeline, A17 QPR1/QPR3 patches, and agent guardrails ([3d2cecd](https://github.com/bl4ckswordsman/Shizuku/commit/3d2cecd3e3b2ef6bfc20db50239188409da6210d))
* **a17:** disable JDWP provider for debug app_process on Android 17+ ([ac988a7](https://github.com/bl4ckswordsman/Shizuku/commit/ac988a779d466fa1eb0e56bf36ab6143b1ad7060))
* **a17:** reach package/permission fallbacks and add UserListCompat ([3dc183b](https://github.com/bl4ckswordsman/Shizuku/commit/3dc183b3b987a6c8b402704afbbb482e36e52ad6))
* **a17:** route manager system APIs through compat layer and keep R8 binders ([e4b8f63](https://github.com/bl4ckswordsman/Shizuku/commit/e4b8f637ff6c22494af6ecf05dcd33ffd1effeec))
* **adb:** propagate mDNS host, gate local-network permission, and guard QPR3 redaction ([dc9760b](https://github.com/bl4ckswordsman/Shizuku/commit/dc9760bf954d412ed3150034552cf97776491403))
* **agp9:** enable nonFinalResIds for R8 optimized resource shrinking ([22589dc](https://github.com/bl4ckswordsman/Shizuku/commit/22589dc430226bb06154d730797c136a67a30a4f))


### Dependencies

* **deps:** bump com.squareup.okhttp3:okhttp ([8d2beb4](https://github.com/bl4ckswordsman/Shizuku/commit/8d2beb49dc49c8c421a78deec73b6b50c08c9250))
* **deps:** bump the gradle-minor-and-patch group across 1 directory with 10 updates ([06aac7c](https://github.com/bl4ckswordsman/Shizuku/commit/06aac7ce6450dd0f1e711567abf9912994b826c5))
* **deps:** bump the native-abi group across 1 directory with 2 updates ([fe596ed](https://github.com/bl4ckswordsman/Shizuku/commit/fe596ed702a0be60a3a9fec8c1fbe315211051b0))


### Miscellaneous

* re-trigger release 13.7.2 ([93f2364](https://github.com/bl4ckswordsman/Shizuku/commit/93f2364544ae311cf4ae83ee8981287a38ad1457))

## [13.7.2](https://github.com/bl4ckswordsman/Shizuku/compare/v13.7.1...v13.7.2) (2026-12-22)


### Bug Fixes

* **a17:** disable JDWP provider for debug app_process on Android 17+ ([ac988a7](https://github.com/bl4ckswordsman/Shizuku/commit/ac988a779d466fa1eb0e56bf36ab6143b1ad7060))
* **a17:** reach package/permission fallbacks and add UserListCompat ([3dc183b](https://github.com/bl4ckswordsman/Shizuku/commit/3dc183b3b987a6c8b402704afbbb482e36e52ad6))
* **a17:** route manager system APIs through compat layer and keep R8 binders ([e4b8f63](https://github.com/bl4ckswordsman/Shizuku/commit/e4b8f637ff6c22494af6ecf05dcd33ffd1effeec))
* **adb:** propagate mDNS host, gate local-network permission, and guard QPR3 redaction ([dc9760b](https://github.com/bl4ckswordsman/Shizuku/commit/dc9760bf954d412ed3150034552cf97776491403))


### Dependencies

* **deps:** bump com.squareup.okhttp3:okhttp ([8d2beb4](https://github.com/bl4ckswordsman/Shizuku/commit/8d2beb49dc49c8c421a78deec73b6b50c08c9250))
* **deps:** bump the gradle-minor-and-patch group across 1 directory with 10 updates ([06aac7c](https://github.com/bl4ckswordsman/Shizuku/commit/06aac7ce6450dd0f1e711567abf9912994b826c5))
* **deps:** bump the native-abi group across 1 directory with 2 updates ([fe596ed](https://github.com/bl4ckswordsman/Shizuku/commit/fe596ed702a0be60a3a9fec8c1fbe315211051b0))

## [13.7.1](https://github.com/bl4ckswordsman/Shizuku/compare/v13.7.0...v13.7.1) (2026-12-18)


### Bug Fixes

* **a17:** configure release pipeline, A17 QPR1/QPR3 patches, and agent guardrails ([3d2cecd](https://github.com/bl4ckswordsman/Shizuku/commit/3d2cecd3e3b2ef6bfc20db50239188409da6210d))

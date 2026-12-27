# Speech dependencies

Vosk API 0.3.47, copyright Alpha Cephei Inc., is distributed under Apache-2.0.
The bundled small English US model 0.15 is distributed under Apache-2.0.
Source and license: https://github.com/alphacep/vosk-api
Model and license listing: https://alphacephei.com/vosk/models
The Apache-2.0 license is included at the repository root as LICENSE-APACHE.

The Vosk Android native library incorporates Kaldi and its native dependencies;
upstream build and license details are maintained in the Vosk source tree.
The build includes only its native library, not the Java/JNA adapter.

Pinyin search uses [rust-pinyin 0.11.0](https://github.com/mozillazg/rust-pinyin),
[MIT licensed](licenses/pinyin-MIT.txt), with only its plain-text reading feature enabled. Cargo.lock pins
the package checksum. It supplies character readings, not language-model phrase
pronunciation; polyphonic characters use their default reading.

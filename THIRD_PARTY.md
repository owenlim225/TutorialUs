# Third-party components

The [preparation script](app/prepare.cjs) records download URLs and SHA-256 digests.
Downloaded files and generated native binaries are excluded from source control.

| Component | Use |
| --- | --- |
| [whisper.cpp 1.8.3](https://github.com/ggml-org/whisper.cpp/tree/v1.8.3) | On-device speech recognition and a test audio sample |
| [Whisper Tiny](https://huggingface.co/ggerganov/whisper.cpp) | Multilingual speech model derived from [OpenAI Whisper](https://github.com/openai/whisper) |
| [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android) | OCR and bundled native image libraries |
| [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) | English OCR data |
| [JSON-java 20250517](https://github.com/stleary/JSON-java) | Host-side timeline tests only |

The [asset packaging script](app/package-assets.cjs) includes license texts for Whisper, whisper.cpp, and Tesseract4Android.
Review upstream notices for the models, training data files, and transitive native libraries before distributing a release.

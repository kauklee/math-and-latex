# MathDesign

An Android math workspace written in Kotlin and Java. Seshat recognizes pen strokes, RapidLaTeX OCR recognizes photos, and Symja performs symbolic analysis.

## Build

Use JDK 21 or newer, Android SDK Platform 36, Build Tools 35.0.0, NDK 27.2.12479018, and CMake 3.22.1. The app requires Android 12 or newer and supports arm64-v8a and x86_64.

~~~sh
./gradlew :app:assembleDebug :app:testDebugUnitTest
~~~

On Windows use `gradlew.bat`. The APK is under `app/build/outputs/apk/debug/`.

The native build downloads Boost 1.74 headers with a pinned SHA-256 checksum. To use a local copy, pass `-PboostHeadersDir=/path/to/boost_1_74_0`. Gradle also resolves Android dependencies during the build.

With a device or emulator connected, run `./gradlew :app:connectedDebugAndroidTest` for the device smoke tests.

## Workspace

- Enter LaTeX and choose **Update canvas**.
- In **Pen input**, write the complete equation and choose **Recognize equation**. Seshat processes the strokes locally. Undo stroke and Clear edit the ink.
- In **Photo**, take a picture or choose an existing image. Drag over the preview to crop to one equation, then choose **Convert photo to LaTeX**. Review and edit the result before replacing the canvas, or open it in the LaTeX editor.
- Tap a component to select it. **Parent**, **Edit**, **Delete**, and **Undo** modify the canvas. Fraction, Power, and Root wrap the selection or insert a sample structure.
- **Evaluate with Symja** evaluates supported expressions. **Identify pattern with Symja** classifies equations using symbolic predicates.

Photo recognition runs entirely on the device. The ONNX models and vocabulary are bundled in the APK. No account, server, API key, model download, or Internet permission is required at runtime. The first recognition initializes the models and may take longer. The model files add about 139 MB before APK packaging.

Use a sharp, well-lit crop of one equation. Handwriting, complex layouts, and low contrast can produce errors. The canvas supports a subset of LaTeX without matrices or subscripts. The review editor retains the recognized LaTeX for correction or copying.

## Recognition models

Photo OCR uses quantized [RapidLaTeX OCR](https://github.com/RapidAI/RapidLaTeXOCR) models, derived from [LaTeX-OCR](https://github.com/lukas-blecher/LaTeX-OCR), through ONNX Runtime for Android. The models are under `app/src/main/assets/formula_ocr`. `FormulaPixels.kt` implements image preparation and `FormulaModel.kt` handles local decoding. The decoder is capped at 256 tokens.

The upstream model release is v0.0.0. `tools/quantize-formula-models.py` records the quantization and final-token projection transformation. See `third_party/rapidlatexocr` for attribution, license, and checksums.

Seshat source is under `app/src/main/cpp/seshat` and its models under `app/src/main/assets/seshat/Config`. The app accepts up to 48 strokes per pen request. `tools/vendor-seshat.mjs` documents the Android source adaptations.

## Licenses

Seshat and its included RNNLIB code are GPLv3 or later. See `third_party/seshat/LICENSE` and the source notices. Linking the native library may impose GPL obligations on distribution of the combined app. Review licenses and corresponding-source requirements before distributing it. RapidLaTeX OCR uses MIT terms. ONNX Runtime uses the MIT License. Boost and Symja have their own license terms.

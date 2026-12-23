# RapidLaTeX OCR

Models are derived from [RapidLaTeX OCR](https://github.com/RapidAI/RapidLaTeXOCR), copyright 2023 RapidAI, MIT license. The upstream model release is [v0.0.0](https://github.com/RapidAI/RapidLaTeXOCR/releases/tag/v0.0.0). Its architecture derives from [LaTeX-OCR](https://github.com/lukas-blecher/LaTeX-OCR), copyright 2021 Lukas Blecher, MIT license.

The ONNX graphs were dynamically quantized with ONNX Runtime 1.20.1. The decoder was modified to project only the final token position. The tokenizer is unchanged. The transformation is recorded in `tools/quantize-formula-models.py`.

The device test images 2.png and 5.png are from the RapidLaTeX OCR repository's `tests/test_files` directory at commit `21a6365738e6ae74006983ee023755f508739532`.

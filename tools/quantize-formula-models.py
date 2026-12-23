"""Quantize RapidLaTeXOCR transformer weights. Requires onnxruntime==1.20.1 and onnx==1.17.0."""
import argparse
from pathlib import Path

import onnx
from onnx import TensorProto, helper
from onnxruntime.quantization import QuantType, quantize_dynamic

parser = argparse.ArgumentParser()
parser.add_argument("source", type=Path)
parser.add_argument("destination", type=Path)
args = parser.parse_args()
args.destination.mkdir(parents=True, exist_ok=True)
for name in ("encoder", "decoder", "image_resizer"):
    quantize_dynamic(
        str(args.source / f"{name}.onnx"),
        str(args.destination / f"{name}.onnx"),
        weight_type=QuantType.QInt8,
        op_types_to_quantize=["MatMul", "Gemm"],
        per_channel=True,
    )
# Only the final position is used for autoregressive decoding. Move the
# projection to that position to avoid returning all vocabulary logits.
decoder_path = args.destination / "decoder.onnx"
decoder = onnx.load(str(decoder_path))
source = "/norm/Add_1_output_0"
for index, node in enumerate(decoder.graph.node):
    if node.op_type == "DynamicQuantizeLinear" and node.input[0] == source:
        node.input[0] = "last_hidden"
        decoder.graph.node.insert(index, helper.make_node(
            "Gather", [source, "last_position"], ["last_hidden"], axis=1
        ))
        decoder.graph.initializer.append(helper.make_tensor(
            "last_position", TensorProto.INT64, [1], [-1]
        ))
        dimension = decoder.graph.output[0].type.tensor_type.shape.dim[1]
        dimension.ClearField("dim_param")
        dimension.dim_value = 1
        break
else:
    raise RuntimeError("Unexpected decoder graph")
onnx.checker.check_model(decoder)
onnx.save(decoder, str(decoder_path))
(args.destination / "tokenizer.json").write_bytes((args.source / "tokenizer.json").read_bytes())

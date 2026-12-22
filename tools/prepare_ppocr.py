# Adds the "best letter" step to the PP-OCRv6 small reading model, so the app does not have to compare
# 18710 scores per step itself. Usage: python tools/prepare_ppocr.py inference.onnx app/src/main/assets/ppocr/rec.onnx
import onnx,sys
from onnx import helper as h, TensorProto as T
m=onnx.load(sys.argv[1]); g=m.graph; o=g.output[0].name; v=max(x.version for x in m.opset_import if x.domain in('','ai.onnx'))
g.node.append(h.make_node('ArgMax',[o],['best'],axis=2,keepdims=0))
if v>=18:
    g.initializer.append(h.make_tensor('honya_axes',T.INT64,[1],[2])); g.node.append(h.make_node('ReduceMax',[o,'honya_axes'],['score'],keepdims=0))
else: g.node.append(h.make_node('ReduceMax',[o],['score'],axes=[2],keepdims=0))
del g.output[:]; g.output.extend([h.make_tensor_value_info('best',T.INT64,[None,None]),h.make_tensor_value_info('score',T.FLOAT,[None,None])])
onnx.checker.check_model(m); onnx.save(m,sys.argv[2]); print('opset',v)

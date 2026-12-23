# Usage: python compact.py model_opt.tflite midas.tflite
import sys,copy,flatbuffers,numpy as np
from ai_edge_litert import schema_py_generated as t
m=t.ModelT.InitFromObj(t.Model.GetRootAsModel(open(sys.argv[1],'rb').read(),0))
g=m.subgraphs[0]
code=t.OperatorCodeT()
code.builtinCode=code.deprecatedBuiltinCode=t.BuiltinOperator.DEQUANTIZE
code.version=2
m.operatorCodes.append(code)
ops=[]
for idx,x in enumerate(list(g.tensors)):
 b=m.buffers[x.buffer]
 if x.type!=t.TensorType.FLOAT32 or b.data is None or len(b.data)<512 or len(x.shape)!=4: continue
 y=copy.deepcopy(x)
 y.type=t.TensorType.FLOAT16
 y.name=x.name+b'_fp16'
 buf=t.BufferT(); buf.data=b.data.view('<f4').astype('<f2').view(np.uint8)
 assert np.isfinite(buf.data.view('<f2')).all()
 y.buffer=len(m.buffers);m.buffers.append(buf)
 x.buffer=0;b.data=None
 op=t.OperatorT();op.opcodeIndex=len(m.operatorCodes)-1;op.inputs=[len(g.tensors)];op.outputs=[idx]
 op.builtinOptionsType=t.BuiltinOptions.DequantizeOptions;op.builtinOptions=t.DequantizeOptionsT()
 ops.append(op);g.tensors.append(y)
g.operators=ops+g.operators
builder=flatbuffers.Builder(64000000);builder.Finish(m.Pack(builder),file_identifier=b'TFL3')
open(sys.argv[2],'wb').write(builder.Output())
print(len(ops),'weights converted')

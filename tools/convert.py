import tensorflow as tf, numpy as np
from tensorflow.python.framework.convert_to_constants import convert_variables_to_constants_v2
base=tf.keras.applications.MobileNet(input_shape=(224,224,3),weights=None,include_top=False,pooling='avg')
net=tf.keras.Model(base.input,tf.keras.layers.Dense(10,activation='softmax')(base.output))
net.load_weights("nima.h5")
fn=tf.function(lambda x:net(x,training=False)).get_concrete_function(tf.TensorSpec([1,224,224,3],tf.float32))
frozen=convert_variables_to_constants_v2(fn)
c=tf.lite.TFLiteConverter.from_concrete_functions([frozen])
c.optimizations=[tf.lite.Optimize.DEFAULT]
c.target_spec.supported_types=[tf.float16]
data=c.convert()
open('nima.tflite','wb').write(data)
from PIL import Image
i=tf.lite.Interpreter(model_content=data)
i.allocate_tensors()
for img in ['pose.jpg','zidane.jpg']:
 a=np.asarray(Image.open(img).resize((224,224)),np.float32)[None,...]/127.5-1
 i.set_tensor(i.get_input_details()[0]['index'],a);i.invoke()
 y=i.get_tensor(i.get_output_details()[0]['index'])
 print(img, net(a).numpy()@np.arange(1,11),y@np.arange(1,11))
 assert np.max(np.abs(net(a).numpy()-y))<.01

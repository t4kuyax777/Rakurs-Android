# Usage: python prompts.py <checkpoint directory> <asset directory>
from tokenizers import Tokenizer
import onnxruntime as rt
from pathlib import Path
import numpy as np,sys
src,dst=map(Path,sys.argv[1:])
labels=[
('Закат','a sunset with glowing orange sky and dark silhouettes'),
('Горы','a scenic mountain landscape with peaks in the distance'),
('Лес','a green forest landscape with trees'),
('У воды','a lake or river with reflections on the water'),
('Море','a beach with ocean waves and coastline'),
('Пальмы','palm trees against the sky'),
('Архитектура','the exterior architecture of buildings and houses'),
('Улица','a city street with a road and buildings'),
('Ночной город','a city at night with bright lights'),
('Автомобиль','a close up of a car'),
('Цветы','a close up of colorful flowers'),
('Зелень','a close up of green leaves and plants in pots'),
('Интерьер','a living room interior with furniture'),
('Деталь интерьера','a cushion on a sofa'),
('Натюрморт','objects on a table in a still life'),
('Еда','a close up of a meal on a plate'),
('Животное','an animal in focus'),
('Птица','a bird in focus'),
('Небо','clouds and open sky'),
('Предмет','a single object against a plain background'),
('Дорога','a road leading to the horizon in the countryside'),
('Снег','a snowy winter landscape'),
('Отражения','reflections in glass windows'),
('Детали','a close up of a textured surface'),
('Пейзаж','a wide landscape with depth and a distant horizon'),
('Силуэт','a backlit silhouette in dramatic lighting'),
('Свет и тень','a pattern of sunlight and shadows on a wall'),
('Растения','a garden with lush green vegetation')]
tokenizer=Tokenizer.from_file(str(src/'v1tokenizer.json'))
sess=rt.InferenceSession(str(src/'text_model.onnx'),providers=['CPUExecutionProvider'])
def vector(text):
 ids=tokenizer.encode(text).ids
 assert len(ids)<=77
 x=np.array([ids+[0]*(77-len(ids))],np.int64)
 v=sess.run(None,{'input_ids':x})[0][0]
 return v/np.linalg.norm(v)
bank=[]
for label,desc in labels:
 v=np.mean([vector(t+desc)for t in ('a photo of ','a beautiful photograph of ','a smartphone picture of ')],axis=0)
 bank.append(v/np.linalg.norm(v))
np.array(bank,dtype='>f4').tofile(dst/'labels.bin')
(dst/'labels.txt').write_text('\n'.join(x[0]for x in labels)+'\n')

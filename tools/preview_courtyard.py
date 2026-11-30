"""Render the authored coordinate plan directly from its semantic masks."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
from author_courtyard import masks

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'reference/courtyard-0.11.0/previews'
OUT.mkdir(parents=True,exist_ok=True)
roles=masks()
colors={'grass':'#7caf55','path':'#b29a60','collector':'#8262b4','wall':'#929798','fountain':'#518ab5'}
image=Image.new('RGB',(900,1130),'#f3f1eb');d=ImageDraw.Draw(image)
font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',18)
small=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',14)
title=ImageFont.truetype('C:/Windows/Fonts/arialbd.ttf',27)
d.text((34,20),'Luminariton tower and courtyard',font=title,fill='#282730')
d.text((34,58),'25 × 25 courtyard · north / tower at the top · 0.11.0',font=font,fill='#4e4b57')
cell=24;left=62;top=106
def box(x,z):return(left+x*cell,top+z*cell,left+(x+1)*cell-1,top+(z+1)*cell-1)
for x in range(9,16):
    for z in range(7):d.rectangle(box(x,z),fill='#b4a9c5',outline='#9584ab')
d.text((left+10*cell,top+2*cell),'7 × 7 tower',font=small,fill='#282730')
for role,cells in roles.items():
    for x,z in cells:d.rectangle(box(x,z+7),fill=colors[role],outline='#f3f1eb')
for x in (9,15):
    for z in (4,5,6):d.rectangle(box(x,z),fill=colors['wall'])
for x in range(10,15):
    for z in (5,6):d.rectangle(box(x,z),fill=colors['path'])
for x in range(25):d.text((left+x*cell+7,top+32*cell+7),chr(65+x),font=small,fill='#282730')
for z in range(25):d.text((25,top+(z+7)*cell+4),str(z+1),font=small,fill='#282730')
coverage={(x+dx,z+dz) for x,z in roles['collector'] for dx in (-1,0,1,2) for dz in (-1,0,1,2)} & roles['grass']
for x,z in coverage:
    x1,y1,_,_=box(x,z+7);d.ellipse((x1+10,y1+10,x1+13,y1+13),fill='#f4ffd2')
for i,(role,color) in enumerate(colors.items()):
    y=166+i*50;d.rectangle((714,y,732,y+18),fill=color)
    d.text((742,y),role.capitalize(),font=small,fill='#282730')
d.text((34,934),'288 garden cells · 180 production planting cells (marked with a dot)',font=font,fill='#282730')
d.text((34,966),'222 courtyard path cells + 10 tower access cells · 12 Collectors',font=font,fill='#282730')
d.text((34,998),'82 perimeter walls + 6 tower returns · 36 fountain Stone Bricks',font=font,fill='#282730')
d.text((34,1030),'1 Water Bucket → 1 returned Bucket · 614 maximum dirt fill (surveyed in game)',font=font,fill='#282730')
d.text((34,1070),'Every plotted cell comes from tools/author_courtyard.py; the raised tower is retained.',font=small,fill='#5c5865')
image.save(OUT/'courtyard-plan.png')
print(OUT/'courtyard-plan.png')

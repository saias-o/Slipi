"""Original short bell motif for the bundled offline alarm."""
import struct, wave, math as m
from pathlib import Path
out=Path(__file__).resolve().parents[1]/'res'/'raw'
out.mkdir(parents=True,exist_ok=True)
sr=24000
track=[0.]*(sr*9)
for t, note,level in [(0,62,.6),(.5,69,.65),(1,74,.64),(1.6,78,.55),(2.6,76,.6),(3.25,69,.45),(4,59,.54),(4.5,66,.66),(5,71,.75),(5.7,74,.56),(6.37,69,.60)]:
    f=440*2**((note-69)/12)
    start=round(t*sr)
    for i in range(min(sr*3,len(track)-start)):
        x=i/sr
        phase=2*m.pi*x*f
        env=m.exp(-x*1.52)*(1-m.exp(-x*46))*min(1,(len(track)-start-i)/6000,(sr*3-i)/6000)
        track[start+i]+=level*env*(m.sin(phase)+.35*m.sin(phase*2.002)+.14*m.sin(phase*3.01)+.025*m.sin(phase*4.06))
with wave.open(str(out/'aube.wav'),'w') as f:
    f.setparams((1,2,sr,0,'NONE','NONE'))
    factor=28500/max(map(abs,track))
    f.writeframes(b''.join(struct.pack('<h',int(a*factor)) for a in track))

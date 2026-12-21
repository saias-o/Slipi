package fr.slipi.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import org.tensorflow.lite.Interpreter;

/** YAMNet float32, 16 kHz mono. Uses its embedded AudioSet label order. */
final class Acoustic implements AutoCloseable {
    private final Interpreter model;
    private final FloatBuffer input;
    private final FloatBuffer output=ByteBuffer.allocateDirect(521*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] scores=new float[521];
    Acoustic(Context c) throws IOException {
        try(AssetFileDescriptor fd=c.getAssets().openFd("yamnet.tflite");
            FileInputStream f=fd.createInputStream()){
            ByteBuffer map=f.getChannel().map(FileChannel.MapMode.READ_ONLY,fd.getStartOffset(),fd.getLength());
            model=new Interpreter(map,new Interpreter.Options().setNumThreads(1));
        }
        int samples=model.getInputTensor(0).numElements();
        if(samples<15000||samples>16500||model.getOutputTensor(0).numElements()!=521){
            model.close();throw new IOException("Dimensions YAMNet");
        }
        input=ByteBuffer.allocateDirect(samples*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }
    void append(short[] pcm,int size,Sound summary){
        for(int i=0;i<size;i++){
            input.put(pcm[i]/32768f);
            if(input.hasRemaining())continue;
            input.rewind();output.rewind();
            model.run(input,output);
            output.rewind();output.get(scores);
            int tag=Sound.classify(scores);
            summary.event(tag);
            input.clear();
        }
    }
    @Override public void close(){
        input.clear();while(input.hasRemaining())input.put(0f);
        Arrays.fill(scores,0);model.close();
    }
}

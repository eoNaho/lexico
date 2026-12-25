package com.lexico.app

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Captures at most 30 seconds of the learner's own voice into private cache. */
internal class VoiceRecorder(private val context:Context){
    @Volatile private var running=false
    @Volatile private var closed=false
    fun begin(){check(!closed);running=true}
    fun stop(){running=false}
    fun close(){closed=true;running=false}
    @SuppressLint("MissingPermission") // caller requests RECORD_AUDIO before beginning
    suspend fun capture(autoSilence:Boolean=false):File?=withContext(Dispatchers.IO){
        val min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)
        check(min>0){"Microfone PCM indisponível."}
        val chunk=ByteArray(2048);val bytes=ByteArrayOutputStream()
        val recorder=AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,maxOf(min,4096))
        try{
            check(recorder.state==AudioRecord.STATE_INITIALIZED){"Não foi possível abrir o microfone."}
            if(!running||closed)return@withContext null
            recorder.startRecording()
            val max=16000*2*30
            var voiced=0;var quiet=0;var detected=false
            while(running&&!closed&&bytes.size()<max){
                val n=recorder.read(chunk,0,minOf(chunk.size,max-bytes.size()),AudioRecord.READ_BLOCKING)
                if(n<0)throw IllegalStateException("Falha ao capturar a voz.")
                if(n>0){
                    bytes.write(chunk,0,n)
                    if(autoSilence){
                        var sum=0.0
                        for(i in 0 until n-1 step 2){val v=((chunk[i+1].toInt() shl 8) or (chunk[i].toInt() and 255));sum+=v.toDouble()*v}
                        val rms=kotlin.math.sqrt(sum/maxOf(1,n/2))
                        if(rms>450){voiced+=n;quiet=0;if(voiced>=6400)detected=true}else quiet+=n
                        if(detected&&quiet>=32000)break
                        if(!detected&&bytes.size()>=160000)break
                    }
                }
            }
            if(autoSilence&&!detected)return@withContext null
        }finally{runCatching{recorder.stop()};recorder.release();running=false}
        if(closed||bytes.size()<2)return@withContext null
        val raw=bytes.toByteArray()
        val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36+raw.size).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1.toShort()).putShort(1.toShort()).putInt(16000).putInt(32000)
            .putShort(2.toShort()).putShort(16.toShort()).put("data".toByteArray()).putInt(raw.size).array()
        val file=File.createTempFile("lexico-voice-",".wav",context.cacheDir)
        try{file.outputStream().use{it.write(header);it.write(raw)};if(closed){file.delete();null}else file}
        catch(e:Exception){file.delete();throw e}
    }
}

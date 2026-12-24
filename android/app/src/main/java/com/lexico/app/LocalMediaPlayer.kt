package com.lexico.app

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/** Plays only audio served by the local Léxico process. No remote media URLs. */
internal class LocalMediaPlayer(private val notify:(String)->Unit){
    private val handler=Handler(Looper.getMainLooper())
    private var player:MediaPlayer?=null
    private var monitor:Runnable?=null
    fun stop(){
        monitor?.let{handler.removeCallbacks(it)};monitor=null
        player?.let{runCatching{it.release()}};player=null
    }
    fun play(id:String,startMs:Int?,endMs:Int?,rate:Float,repeat:Boolean){
        stop()
        if(!Regex("[a-z0-9-]{1,80}").matches(id)){notify("ID de material inválido.");return}
        try{
            val p=MediaPlayer();player=p
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            p.setDataSource(LocalApi.BASE+"/immersion/audio/"+id)
            p.setOnErrorListener{_,_,_->if(player===p){stop();notify("Não foi possível reproduzir esse áudio. Verifique o formato e o servidor local.")};true}
            p.setOnCompletionListener{if(player===p)stop()}
            p.setOnPreparedListener{
                if(player!==p)return@setOnPreparedListener
                try{
                    val start=(startMs?:0).coerceAtLeast(0)
                    if(p.duration>0 && start>=p.duration){stop();notify("O intervalo está além da duração do áudio.");return@setOnPreparedListener}
                    fun begin(){
                        if(player!==p)return
                        try{p.playbackParams=p.playbackParams.setSpeed(rate.coerceIn(.5f,1.5f));p.start()}catch(e:Exception){stop();notify("Não foi possível iniciar o áudio.");return}
                        if(endMs!=null){
                            val end=minOf(endMs,p.duration.takeIf{it>0}?:endMs)
                            val r=object:Runnable{override fun run(){
                                if(player!==p)return
                                try{if(p.currentPosition>=end){if(repeat){p.seekTo(start.toLong(),MediaPlayer.SEEK_CLOSEST);handler.postDelayed(this,100)}else stop()}else handler.postDelayed(this,80)}
                                catch(_:Exception){stop()}
                            }};monitor=r;handler.post(r)
                        }
                    }
                    if(start>0){p.setOnSeekCompleteListener{m->m.setOnSeekCompleteListener(null);begin()};p.seekTo(start.toLong(),MediaPlayer.SEEK_CLOSEST)}else begin()
                }catch(_:Exception){stop();notify("Erro ao preparar o áudio.")}
            }
            p.prepareAsync()
        }catch(_:Exception){stop();notify("Servidor ou áudio indisponível.")}
    }
}

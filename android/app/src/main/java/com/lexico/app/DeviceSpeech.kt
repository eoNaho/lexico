package com.lexico.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Only uses locally installed voices; no third-party network speech API. */
class DeviceSpeech(private val context:Context,private val message:(String)->Unit) {
    private var engine:TextToSpeech?=null
    private var ready=false
    private var recognizer:SpeechRecognizer?=null
    init {
        engine=TextToSpeech(context){ status->
            ready=status==TextToSpeech.SUCCESS
        }
    }
    fun speak(text:String,lang:String,rate:Float) {
        val e=engine
        if(!ready||e==null){message("Voz do dispositivo ainda indisponível.");return}
        val voices=try{e.voices}catch(_:Exception){null}
        val v=voices?.filter{it.locale.language==lang && !it.isNetworkConnectionRequired && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)}
            ?.sortedWith(compareByDescending<android.speech.tts.Voice>{it.quality}.thenByDescending{it.locale.country==(if(lang=="fr")"FR" else "US")})?.firstOrNull()
        if(v==null){message("Instale uma voz offline de "+(if(lang=="fr")"francês" else "inglês")+" nas configurações de síntese de voz do Android.");return}
        if(e.setVoice(v)!=TextToSpeech.SUCCESS){message("Não foi possível ativar essa voz offline.");return}
        e.setSpeechRate(rate.coerceIn(.5f,1.5f))
        if(e.speak(text,TextToSpeech.QUEUE_FLUSH,null,"lexico-"+System.currentTimeMillis())==TextToSpeech.ERROR)message("Não foi possível reproduzir a voz local.")
    }
    fun stop(){engine?.stop();recognizer?.cancel()}
    fun canRecognize():Boolean=Build.VERSION.SDK_INT>=31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    fun recognize(lang:String,onResult:(String)->Unit) {
        if(!canRecognize()){message("Reconhecimento offline não está disponível neste dispositivo. Use o teclado ou pratique a fala sem pontuação.");return}
        if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){message("Permita o microfone para usar a transcrição local.");return}
        stop();recognizer?.destroy()
        if(Build.VERSION.SDK_INT>=31){
            try{
                val r=SpeechRecognizer.createOnDeviceSpeechRecognizer(context);recognizer=r
                r.setRecognitionListener(object:RecognitionListener{
                    override fun onReadyForSpeech(params:Bundle?){message("Pode falar agora.")}
                    override fun onBeginningOfSpeech(){}
                    override fun onRmsChanged(rmsdB:Float){}
                    override fun onBufferReceived(buffer:ByteArray?){}
                    override fun onEndOfSpeech(){}
                    override fun onError(error:Int){message("Não foi possível transcrever localmente (código $error). Verifique o pacote de idioma offline.")}
                    override fun onResults(results:Bundle?){
                        val first=results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                        if(first.isNullOrBlank())message("Nenhuma fala reconhecida.") else onResult(first)
                    }
                    override fun onPartialResults(partialResults:Bundle?){}
                    override fun onEvent(eventType:Int,params:Bundle?){}
                })
                val intent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply{
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE,if(lang=="fr")"fr-FR" else "en-US")
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS,1)
                }
                r.startListening(intent)
            }catch(_:Exception){message("Reconhecimento offline indisponível.")}
        }
    }
    fun close(){recognizer?.destroy();engine?.stop();engine?.shutdown();engine=null}
}

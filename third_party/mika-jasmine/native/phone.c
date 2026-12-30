// SPDX-License-Identifier: GPL-3.0-or-later
// Adapted from the Luma Soft 1.1 bridge. Keep the two old short JNI names:
// a second native method called convert would collide with the old short symbol.
#include <jni.h>
#include <stddef.h>
#include <string.h>
#include <stdint.h>
#include <pthread.h>
#include <espeak-ng/espeak_ng.h>
#include <espeak-ng/speak_lib.h>

static pthread_mutex_t gate = PTHREAD_MUTEX_INITIALIZER;
static int loaded;
static jstring directory;
static char active[20];

JNIEXPORT jboolean JNICALL Java_io_lumavoice_soft_Speech_init(JNIEnv *j, jclass klass, jstring path) {
    if (!path) return JNI_FALSE;
    pthread_mutex_lock(&gate);
    if (!loaded) {
        const char *base=(*j)->GetStringUTFChars(j,path,NULL);
        if (!base) goto done;
        if (strlen(base) > 500) { (*j)->ReleaseStringUTFChars(j,path,base); goto done; }
        espeak_ng_InitializePath(base);
        (*j)->ReleaseStringUTFChars(j,path,base);
        espeak_ng_ERROR_CONTEXT e=NULL;
        if(espeak_ng_Initialize(&e)!=ENS_OK) {
            espeak_ng_ClearErrorContext(&e);
            goto done;
        }
        if(espeak_ng_InitializeOutput(ENOUTPUT_MODE_SYNCHRONOUS,0,NULL)!=ENS_OK ||
           espeak_ng_SetVoiceByName("en-us")!=ENS_OK) {
            espeak_ng_Terminate();
            goto done;
        }
        directory=(jstring)(*j)->NewGlobalRef(j,path);
        if (!directory) { espeak_ng_Terminate(); goto done; }
        strcpy(active,"en-us");
        loaded=1;
    }
done:;
    int ready=loaded;
    pthread_mutex_unlock(&gate);
    return ready?JNI_TRUE:JNI_FALSE;
}

// eSpeak maintains one active translator per process. Select under the same
// mutex as phonemization, and always reselect en-us for a legacy request.
static jstring phones(JNIEnv *j, jstring input, const char *name) {
    if(!loaded || !input) return NULL;
    if(strcmp(name,active)!=0){
        active[0]=0;
        if (espeak_ng_SetVoiceByName(name)!=ENS_OK) return NULL;
        strcpy(active,name);
    }
    const char *src=(*j)->GetStringUTFChars(j,input,NULL);
    if (!src) return NULL;
    const void *p=src;
    char result[16384]={0}; size_t len=0;
    for(int i=0; p && i<512; ++i) {
        const void *previous=p;
        int mode=espeakPHONEMES_IPA;
        if(strcmp(name,"en-us")) mode |= espeakPHONEMES_TIE | ('^' << 8);
        const char *s=espeak_TextToPhonemes(&p,espeakCHARS_UTF8,mode);
        if (!s) break;
        size_t n=strlen(s);
        if(n+len+2>sizeof(result)) {
            (*j)->ReleaseStringUTFChars(j,input,src);
            return NULL;
        }
        if (len && n) result[len++]=' ';
        memcpy(result+len,s,n); len+=n;
        if (p==previous) break;
    }
    (*j)->ReleaseStringUTFChars(j,input,src);
    result[len]=0;
    return (*j)->NewStringUTF(j,result);
}

JNIEXPORT jstring JNICALL Java_io_lumavoice_soft_Speech_convert(JNIEnv *j,jclass cls,jstring input) {
    pthread_mutex_lock(&gate);
    jstring result = phones(j,input,"en-us");
    pthread_mutex_unlock(&gate);
    return result;
}

JNIEXPORT jstring JNICALL Java_io_lumavoice_soft_LanguagePhones_raw(JNIEnv *j,jclass cls,jstring input,jstring lang){
    if(!lang || !input) return NULL;
    const char *code=(*j)->GetStringUTFChars(j,lang,NULL);
    if(!code) return NULL;
    const char *names[]={"en-us","es","es-419","fr","fr-fr","ru","pt-br","pt","it","de","hi","ko","ar","sw",
        "tr","pl","ca","nl","sv","id","fi","vi","he","uk","el","ms","cs","ro","da","hu","ta","no","th","ur",
        "hr","bg","lt","ml","cy","sk","fa","lv","bn","sr","az","sl","kn","et","mk","is","hy","ne","bs","kk",
        "sq","mr","pa","si","af","ka","be","sd","gu","am","uz","ht","lb","my","ba",NULL};
    jstring result=NULL;
    for(int k=0;names[k];++k) if(strcmp(code,names[k])==0) {
        pthread_mutex_lock(&gate);
        result=phones(j,input,strcmp(code,"fr-fr")==0 ? "fr":names[k]);
        pthread_mutex_unlock(&gate);
        break;
    }
    (*j)->ReleaseStringUTFChars(j,lang,code);
    return result;
}

// CJK lexicons and the orthographic adapters live in the accompanying Java
// sources. Never hold the native translator lock across a managed callback.
JNIEXPORT jstring JNICALL Java_io_lumavoice_soft_Speech_convertLang(JNIEnv *j,jclass cls,jstring input,jstring code) {
    if(!input || !code) return NULL;
    pthread_mutex_lock(&gate);
    jstring base=directory;
    pthread_mutex_unlock(&gate);
    if(!base) return NULL;
    jclass bridge=(*j)->FindClass(j,"io/lumavoice/soft/LanguagePhones");
    if(!bridge) return NULL;
    jmethodID id=(*j)->GetStaticMethodID(j,bridge,"convert",
       "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;");
    if(!id) return NULL;
    return (jstring)(*j)->CallStaticObjectMethod(j,bridge,id,input,code,base);
}

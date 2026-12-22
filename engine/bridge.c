#include <jni.h>
typedef void *handle;
extern int monovm_initialize(int,const char**,const char**);
extern void mono_set_assemblies_path(const char*);
extern handle mono_jit_init_version(const char*,const char*);
extern handle mono_thread_attach(handle);
extern handle mono_domain_assembly_open(handle,const char*);
extern handle mono_assembly_get_image(handle);
extern handle mono_class_from_name(handle,const char*,const char*);
extern handle mono_class_get_method_from_name(handle,const char*,int);
extern handle mono_string_new(handle,const char*);
extern handle mono_runtime_invoke(handle,handle,void**,handle*);
extern void *mono_object_unbox(handle);
extern int setenv(const char*,const char*,int);
static handle domain,method;
static JavaVM *vm;
static jobject bus;
static jmethodID send;
static int transfer(int op,int a,int b,unsigned char *data,int n) {
    JNIEnv *env=0;
    int detach=(*vm)->GetEnv(vm,(void**)&env,JNI_VERSION_1_6)==JNI_EDETACHED;
    if(detach&&(*vm)->AttachCurrentThread(vm,(void**)&env,0)!=0)return -1;
    if(!env||!bus)return -1;
    jbyteArray arr=n?(*env)->NewByteArray(env,n):0;
    if(n&&arr&&(op==3||op==12))(*env)->SetByteArrayRegion(env,arr,0,n,(jbyte*)data);
    int rc=(*env)->CallIntMethod(env,bus,send,op,a,b,arr);
    if((*env)->ExceptionCheck(env)){
        (*env)->ExceptionClear(env);rc=-1;
    }
    if(arr&&rc>0&&rc<=n&&(op==2||op==12))(*env)->GetByteArrayRegion(env,arr,0,rc,(jbyte*)data);
    if(arr)(*env)->DeleteLocalRef(env,arr);
    if(detach)(*vm)->DetachCurrentThread(vm);
    return rc;
}
JNIEXPORT jint JNICALL Java_io_darkman_flash_Extended_run(JNIEnv *env,jobject self,jstring folder,jstring platform,jstring op,jstring path,jstring tpa,jstring nativeDir) {
    (*env)->GetJavaVM(env,&vm);
    if(!domain){
        const char *dir=(*env)->GetStringUTFChars(env,folder,0);
        const char *libs=(*env)->GetStringUTFChars(env,tpa,0);
        const char *native=(*env)->GetStringUTFChars(env,nativeDir,0);
        setenv("DOTNET_SYSTEM_GLOBALIZATION_INVARIANT","1",1);
        setenv("DOTNET_EnableDiagnostics","0",1);
        const char *keys[]={"APP_CONTEXT_BASE_DIRECTORY","TRUSTED_PLATFORM_ASSEMBLIES","NATIVE_DLL_SEARCH_DIRECTORIES","APP_PATHS","System.Globalization.Invariant"};
        const char *values[]={dir,libs,native,dir,"true"};
        if(monovm_initialize(5,keys,values)!=0)return 21;
        mono_set_assemblies_path(dir);
        domain=mono_jit_init_version("Darkman","v4.0.30319");
        (*env)->ReleaseStringUTFChars(env,folder,dir);
        (*env)->ReleaseStringUTFChars(env,tpa,libs);
        (*env)->ReleaseStringUTFChars(env,nativeDir,native);
        if(!domain)return 22;
    }
    mono_thread_attach(domain);
    if(!method){
        const char *base=(*env)->GetStringUTFChars(env,folder,0);
        char file[2048];int i=0;
        while(i<2000&&base[i]){file[i]=base[i];i++;}
        for(int j=0;j<11;j++)file[i+j]="Engine.dll"[j];
        (*env)->ReleaseStringUTFChars(env,folder,base);
        handle assembly=mono_domain_assembly_open(domain,file);
        if(!assembly)return 23;
        handle klass=mono_class_from_name(mono_assembly_get_image(assembly),"","Runner");
        if(!klass)return 24;
        method=mono_class_get_method_from_name(klass,"Run",4);
        if(!method)return 25;
    }
    send=(*env)->GetMethodID(env,(*env)->GetObjectClass(env,self),"transfer","(III[B)I");
    if(!send)return 26;
    bus=(*env)->NewGlobalRef(env,self);
    jstring input[]={platform,op,path};
    void *args[4],*fn=(void*)&transfer;
    for(int i=0;i<3;i++){
        const char *s=(*env)->GetStringUTFChars(env,input[i],0);
        args[i]=mono_string_new(domain,s);
        (*env)->ReleaseStringUTFChars(env,input[i],s);
    }
    args[3]=&fn;
    handle exception=0;
    handle result=mono_runtime_invoke(method,0,args,&exception);
    (*env)->DeleteGlobalRef(env,bus);bus=0;
    return exception||!result?27:*(int*)mono_object_unbox(result);
}

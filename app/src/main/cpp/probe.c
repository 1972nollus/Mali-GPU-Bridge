#include <jni.h>
#include <EGL/egl.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <dlfcn.h>
#include "virglrenderer.h"
static void fence(void *cookie, uint32_t f) {(void)cookie;(void)f;}
JNIEXPORT jstring JNICALL Java_nl_gpubridge_test_MainActivity_probe(JNIEnv *env,jobject self) {
 (void)self;
 char msg[512]="VIRGL ERROR";
 void *lib=dlopen("libvirglrenderer.so",RTLD_NOW);
 if(!lib) return (*env)->NewStringUTF(env,dlerror());
 int (*init)(void*,int,struct virgl_renderer_callbacks*)=dlsym(lib,"virgl_renderer_init");
 void (*caps)(uint32_t,uint32_t*,uint32_t*)=dlsym(lib,"virgl_renderer_get_cap_set");
 void (*cleanup)(void*)=dlsym(lib,"virgl_renderer_cleanup");
 if(!init||!caps||!cleanup){dlclose(lib);return (*env)->NewStringUTF(env,"VIRGL missing symbols");}
 static int cookie;
 struct virgl_renderer_callbacks cb={0};
 cb.version=1; cb.write_fence=fence;
 int rc=init(&cookie,VIRGL_RENDERER_USE_EGL|VIRGL_RENDERER_USE_GLES|VIRGL_RENDERER_USE_SURFACELESS,&cb);
 if(rc==0){uint32_t v1=0,s1=0,v2=0,s2=0;caps(1,&v1,&s1);caps(2,&v2,&s2);snprintf(msg,sizeof(msg),"VIRGL INIT OK | capset1 version=%u bytes=%u | capset2 version=%u bytes=%u",v1,s1,v2,s2);cleanup(&cookie);}
 else snprintf(msg,sizeof(msg),"VIRGL INIT ERROR %d",rc);
 dlclose(lib);
 return (*env)->NewStringUTF(env,msg);
}

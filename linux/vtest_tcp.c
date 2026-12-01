#define _GNU_SOURCE
#include <sys/socket.h>
#include <sys/un.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <dlfcn.h>
#include <unistd.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <stddef.h>
int connect(int fd,const struct sockaddr *addr,socklen_t len) {
 int (*real_connect)(int,const struct sockaddr*,socklen_t)=dlsym(RTLD_NEXT,"connect");
 const char *target=getenv("VTEST_SOCKET_NAME");
 if(addr && addr->sa_family==AF_UNIX && target && len>offsetof(struct sockaddr_un,sun_path)) {
 const struct sockaddr_un *u=(const void*)addr;
 size_t n=len-offsetof(struct sockaddr_un,sun_path);
 if(n>sizeof(u->sun_path)) n=sizeof(u->sun_path);
 if(strnlen(u->sun_path,n)==strlen(target) && !memcmp(u->sun_path,target,strlen(target))) {
 int tcp=socket(AF_INET,SOCK_STREAM|SOCK_CLOEXEC,0);
 if(tcp<0)return -1;
 struct sockaddr_in dst={.sin_family=AF_INET,.sin_port=htons(20000),.sin_addr.s_addr=htonl(INADDR_LOOPBACK)};
 if(real_connect(tcp,(void*)&dst,sizeof(dst))<0){close(tcp);return -1;}
 if(dup2(tcp,fd)<0){close(tcp);return -1;}
 close(tcp);
 fprintf(stderr,"vtest-tcp: connected to Android port 20000\n");
 return 0;
 }
 }
 return real_connect(fd,addr,len);
}

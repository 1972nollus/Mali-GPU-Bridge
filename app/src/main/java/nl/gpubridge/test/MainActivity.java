package nl.gpubridge.test;
import android.app.Activity;
import android.os.Bundle;
import android.opengl.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import android.widget.*;
import android.view.*;
import java.nio.*;
import javax.microedition.khronos.opengles.GL10;
import javax.microedition.khronos.egl.EGLConfig;
public class MainActivity extends Activity {
 private native String probe();
 volatile Process vtest;
 volatile String vtestLog="";
 String serverCommand(String cmd) throws Exception {
   if(cmd.equals("VTESTLOG")) return vtestLog;
   if(cmd.equals("VTESTSTOP")) {if(vtest!=null)vtest.destroy();return "STOP REQUESTED";}
   if(vtest!=null && vtest.isAlive()) return "VTEST ALREADY RUNNING";
   String dir=getApplicationInfo().nativeLibraryDir;
   java.util.ArrayList<String> args=new java.util.ArrayList<>();
   args.add(dir+"/libvtestexec.so");
   if(cmd.equals("VTESTHELP")) args.add("--help");
   else {for(String a:cmd.substring(11).trim().split(" +")) if(!a.isEmpty()) args.add(a.replace("@SOCKET@",getFilesDir()+"/vtest.sock"));}
   ProcessBuilder pb=new ProcessBuilder(args).redirectErrorStream(true);
   pb.environment().put("LD_LIBRARY_PATH",dir);
   pb.environment().put("TMPDIR",getFilesDir().getAbsolutePath());
   pb.environment().put("VTEST_SOCKET_NAME",getFilesDir()+"/vtest.sock");
   vtestLog="";
   Process proc=pb.start();vtest=proc;
   new Thread(()->{try(java.io.BufferedReader rd=new java.io.BufferedReader(new java.io.InputStreamReader(proc.getInputStream()))){String line;while((line=rd.readLine())!=null){vtestLog=(vtestLog+line+"\n");if(vtestLog.length()>12000)vtestLog=vtestLog.substring(vtestLog.length()-12000);}vtestLog+="EXIT "+proc.waitFor();}catch(Exception e){vtestLog+=e;}}).start();
   return "VTEST STARTED";
 }
 void proxyLoop(){
   try(ServerSocket listener=new ServerSocket(20000,4,InetAddress.getByName("127.0.0.1"))){
    listener.setSoTimeout(1000);
    while(running){try{Socket tcp=listener.accept();new Thread(()->{
      try(Socket t=tcp;android.net.LocalSocket unix=new android.net.LocalSocket()){
       unix.connect(new android.net.LocalSocketAddress(getFilesDir()+"/vtest.sock",android.net.LocalSocketAddress.Namespace.FILESYSTEM));
       Thread up=new Thread(()->{try{pump(t.getInputStream(),unix.getOutputStream());unix.shutdownOutput();}catch(Exception ignored){try{unix.close();}catch(Exception e){}}});up.start();
       pump(unix.getInputStream(),t.getOutputStream());
      }catch(Exception e){vtestLog+="\nPROXY "+e;}
    }).start();}catch(SocketTimeoutException ignored){}}
   }catch(Exception e){vtestLog+="\nPROXY "+e;}
 }
 static void pump(java.io.InputStream in,java.io.OutputStream out)throws java.io.IOException{byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);out.flush();}}

 GLSurfaceView gl; TextView info; volatile String socketStatus="Starting"; volatile ServerSocket server; volatile Socket client; volatile long rx=0,tx=0; volatile boolean running=true; volatile float speed=45f; volatile String nativeStatus="not tested"; volatile String gpuInfo="not ready";
 public void onCreate(Bundle b){super.onCreate(b); try {System.loadLibrary("epoxy"); System.loadLibrary("virglrenderer"); nativeStatus="VIRGL LIBRARIES LOADED";} catch(LinkageError e){nativeStatus="VIRGL LOAD ERROR: "+e.getMessage();} gl=new GLSurfaceView(this); gl.setEGLContextClientVersion(3); gl.setEGLConfigChooser(8,8,8,0,16,0); info=new TextView(this); info.setTextColor(-1); info.setTextSize(20); info.setPadding(24,16,24,16); info.setBackgroundColor(0xAA000000); FrameLayout f=new FrameLayout(this); f.addView(gl); f.addView(info,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP)); setContentView(f); gl.setRenderer(new Cube()); new Thread(()->proxyLoop()).start(); new Thread(()->{try {server=new ServerSocket(); server.setReuseAddress(true); server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),19999)); socketStatus="TCP listening: 127.0.0.1:19999"; while(running){try(Socket s=server.accept()){client=s;s.setSoTimeout(3000); byte[] a=new byte[1024]; int n=s.getInputStream().read(a); if(n>0){rx+=n; String cmd=new String(a,0,n,StandardCharsets.UTF_8).trim(); String response="MALI BRIDGE OK"; if(cmd.equals("VTESTHELP")||cmd.equals("VTESTLOG")||cmd.equals("VTESTSTOP")||cmd.startsWith("VTESTSTART ")){try{response=serverCommand(cmd);}catch(Exception e){response="VTEST ERROR "+e;}} else if(cmd.equals("CAPS")) {try {System.loadLibrary("virglprobe"); response=probe();}catch(LinkageError e){response="JNI ERROR "+e.getMessage();}} else if(cmd.equals("VIRGL")) response=nativeStatus; else if(cmd.equals("INFO")) response=gpuInfo; else if(cmd.startsWith("SPEED ")){try{float v=Float.parseFloat(cmd.substring(6)); if(!Float.isFinite(v)||Math.abs(v)>360) throw new IllegalArgumentException(); speed=v; response="OK SPEED "+v;}catch(Exception e){response="ERR SPEED";}} else if(cmd.equals("PIXEL")){java.util.concurrent.FutureTask<String> task=new java.util.concurrent.FutureTask<>(()->{ByteBuffer pixel=ByteBuffer.allocateDirect(4); int[] viewport=new int[4]; GLES30.glGetIntegerv(GLES30.GL_VIEWPORT,viewport,0); GLES30.glReadPixels(viewport[2]/2,viewport[3]/2,1,1,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,pixel); return "PIXEL "+(pixel.get(0)&255)+" "+(pixel.get(1)&255)+" "+(pixel.get(2)&255)+" "+(pixel.get(3)&255)+" GLERR "+GLES30.glGetError();}); gl.queueEvent(task); try{response=task.get(2,java.util.concurrent.TimeUnit.SECONDS);}catch(Exception e){task.cancel(false);response="ERR GL timeout";}} byte[] reply=(response+"\n").getBytes(StandardCharsets.UTF_8); s.getOutputStream().write(reply); s.getOutputStream().flush(); tx+=reply.length; socketStatus="Received: "+new String(a,0,n,StandardCharsets.UTF_8).replaceAll("[\\p{Cntrl}]"," ");}} catch(Exception e){if(running)socketStatus=e.toString();} finally{client=null;}}}catch(Exception e){socketStatus=e.toString();}}).start(); }
 protected void onPause(){super.onPause();gl.onPause();} protected void onResume(){super.onResume();gl.onResume();} protected void onDestroy(){running=false;if(vtest!=null)vtest.destroy();try{if(client!=null)client.close();if(server!=null)server.close();}catch(Exception e){}super.onDestroy();}
 class Cube implements GLSurfaceView.Renderer {
 float[] v={-1,-1,-1,1,-1,-1,1,1,-1,-1,1,-1,-1,-1,1,1,-1,1,1,1,1,-1,1,1};
 short[] ix={0,1,2,0,2,3,4,6,5,4,7,6,0,4,5,0,5,1,3,2,6,3,6,7,0,3,7,0,7,4,1,5,6,1,6,2};
 FloatBuffer vb=ByteBuffer.allocateDirect(v.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer(); ShortBuffer ib=ByteBuffer.allocateDirect(ix.length*2).order(ByteOrder.nativeOrder()).asShortBuffer();
 float[] p=new float[16],m=new float[16],out=new float[16]; int program; long start=System.nanoTime(),last=start; int frames; String gpu="";
 int shader(int type,String src){int s=GLES30.glCreateShader(type);GLES30.glShaderSource(s,src);GLES30.glCompileShader(s);int[] ok=new int[1];GLES30.glGetShaderiv(s,GLES30.GL_COMPILE_STATUS,ok,0);if(ok[0]==0)throw new RuntimeException(GLES30.glGetShaderInfoLog(s));return s;}
 public void onSurfaceCreated(GL10 unused,EGLConfig c){vb.put(v).position(0);ib.put(ix).position(0);gpu=GLES30.glGetString(GLES30.GL_RENDERER)+" | "+GLES30.glGetString(GLES30.GL_VERSION);gpuInfo=gpu;program=GLES30.glCreateProgram();GLES30.glAttachShader(program,shader(GLES30.GL_VERTEX_SHADER,"#version 300 es\nlayout(location=0) in vec3 pos; uniform mat4 mvp; out vec3 col; void main(){col=pos*0.4+0.6;gl_Position=mvp*vec4(pos,1.0);}"));GLES30.glAttachShader(program,shader(GLES30.GL_FRAGMENT_SHADER,"#version 300 es\nprecision mediump float; in vec3 col; out vec4 frag; void main(){frag=vec4(col,1.0);}"));GLES30.glLinkProgram(program);int[] ok=new int[1];GLES30.glGetProgramiv(program,GLES30.GL_LINK_STATUS,ok,0);if(ok[0]==0)throw new RuntimeException(GLES30.glGetProgramInfoLog(program));GLES30.glEnable(GLES30.GL_DEPTH_TEST);GLES30.glClearColor(.04f,.07f,.12f,1);}
 public void onSurfaceChanged(GL10 u,int w,int h){GLES30.glViewport(0,0,w,h);Matrix.perspectiveM(p,0,45,(float)w/Math.max(1,h),1,100);}
 public void onDrawFrame(GL10 u){long now=System.nanoTime();GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT|GLES30.GL_DEPTH_BUFFER_BIT);Matrix.setIdentityM(m,0);Matrix.translateM(m,0,0,0,-6);Matrix.rotateM(m,0,(now-start)/1e9f*speed,1,1,0);Matrix.multiplyMM(out,0,p,0,m,0);GLES30.glUseProgram(program);GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program,"mvp"),1,false,out,0);GLES30.glEnableVertexAttribArray(0);GLES30.glVertexAttribPointer(0,3,GLES30.GL_FLOAT,false,0,vb);GLES30.glDrawElements(GLES30.GL_TRIANGLES,ix.length,GLES30.GL_UNSIGNED_SHORT,ib);frames++;if(now-last>=1000000000L){String msg=gpu+"\n"+nativeStatus+"\nFPS: "+Math.round(frames*1e9/(now-last))+" | "+socketStatus+"\nRX: "+rx+" bytes | TX: "+tx+" bytes";runOnUiThread(()->info.setText(msg));frames=0;last=now;}}
 }
}
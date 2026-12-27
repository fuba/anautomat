package dev.androiduse;

import android.content.Context;
import android.net.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

final class LiveWifi {
 final String key=LiveMonitor.hex(LiveMonitor.secret());
 final Context ctx;
 final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
 final Map<Socket,ArrayBlockingQueue<String>> feeds=new ConcurrentHashMap<>();
 volatile ServerSocket server;
 volatile boolean closed,failed;
 volatile String link;
 volatile int viewers;
 LiveWifi(Context ctx){this.ctx=ctx;new Thread(this::serve,"Live-WiFi").start();}
 static InetAddress address(Context ctx)throws IOException{
  ConnectivityManager cm=ctx.getSystemService(ConnectivityManager.class);
  for(Network n:cm.getAllNetworks()){
   NetworkCapabilities caps=cm.getNetworkCapabilities(n);
   LinkProperties props=cm.getLinkProperties(n);
   if(caps==null||props==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN))continue;
   for(LinkAddress l:props.getLinkAddresses())if(l.getAddress() instanceof Inet4Address&&l.getAddress().isSiteLocalAddress())return l.getAddress();
  }
  throw new IOException();
 }
 void serve(){
  try(ServerSocket s=new ServerSocket()){
   server=s;
   InetAddress ip=address(ctx);
   s.bind(new InetSocketAddress(ip,0),8);s.setSoTimeout(2000);
   link="http://"+ip.getHostAddress()+":"+s.getLocalPort()+"/#"+key;
   long checked=0;
   while(!closed){
    long now=android.os.SystemClock.elapsedRealtime();
    if(checked==0||now-checked>=2000){if(!ip.equals(address(ctx)))break;checked=now;}
    try{
     Socket client=s.accept();
     if(sockets.size()>=10){client.close();continue;}
     sockets.add(client);
     if(closed){client.close();break;}
     new Thread(()->handle(client),"Live-reader").start();
    }catch(SocketTimeoutException idle){}
   }
  }catch(Exception ignored){}
  finally{if(!closed){failed=true;close();}}
 }
 void send(String line){
  for(ArrayBlockingQueue<String> q:feeds.values())if(!q.offer(line)){q.poll();q.offer(line);}
 }
 static String headers(InputStream in)throws IOException{
  StringBuilder s=new StringBuilder();
  while(s.length()<4096){
   int b=in.read();if(b<0||b>127)throw new IOException();
   s.append((char)b);
   if(b==10&&s.length()>=4&&s.substring(s.length()-4).equals("\r\n\r\n"))return s.toString();
  }
  throw new IOException();
 }
 static boolean allowed(String request,String key){
  for(String line:request.split("\r\n")){
   if(line.regionMatches(true,0,"Authorization:",0,14))
    return MessageDigest.isEqual(line.substring(14).trim().getBytes(StandardCharsets.US_ASCII),("Bearer "+key).getBytes(StandardCharsets.US_ASCII));
  }
  return false;
 }
 void handle(Socket socket){
  try(Socket client=socket){
   client.setSoTimeout(3500);client.setTcpNoDelay(true);
   BufferedInputStream input=new BufferedInputStream(client.getInputStream());
   String request=headers(input);
   boolean page=request.startsWith("GET / HTTP/1.");
   boolean feed=request.startsWith("GET /events HTTP/1.")&&allowed(request,key);
   OutputStream out=client.getOutputStream();
   if(closed||(!page&&!feed)){out.write("HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));return;}
   String type=page?"text/html":"text/plain";
   out.write(("HTTP/1.1 200 OK\r\nContent-Type: "+type+"; charset=utf-8\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
   if(page){
    try(InputStream html=ctx.getAssets().open("live/index.html")){
     byte[] buf=new byte[8192];int n;while((n=html.read(buf))!=-1)out.write(buf,0,n);
    }
    return;
   }
   ArrayBlockingQueue<String> q=new ArrayBlockingQueue<>(96);
   feeds.put(client,q);viewers=feeds.size();
   out.write((System.currentTimeMillis()+" LIVE CONNECTED\n").getBytes(StandardCharsets.US_ASCII));
   while(!closed){
    String line=q.poll(3,TimeUnit.SECONDS);
    out.write((line==null?"\n":line).getBytes(StandardCharsets.UTF_8));out.flush();
   }
  }catch(Exception ignored){}
  finally{sockets.remove(socket);feeds.remove(socket);viewers=feeds.size();}
 }
 void close(){
  closed=true;
  new Thread(()->{
   try{if(server!=null)server.close();}catch(IOException ignored){}
   for(Socket s:sockets)try{s.close();}catch(IOException ignored){}
  },"Live-close").start();
 }
}

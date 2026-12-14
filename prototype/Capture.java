package io.tutorialrecorder.prototype;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.zip.*;

public class Capture extends Service {
    static volatile boolean active;
    final Handler handler=new Handler(Looper.getMainLooper());
    WindowManager windows;
    LinearLayout bar;
    TextView timer;
    Button pause;
    MediaProjection projection;
    VirtualDisplay display;
    MediaRecorder recorder;
    File dir,video;
    int width,height;
    long started,elapsed;
    boolean paused, recording, finishing;
    final ArrayList<Long> markers=new ArrayList<>();
    final Runnable tick=new Runnable(){public void run(){
        long sec=time()/1000;
        timer.setText(String.format(Locale.US,paused?"Ⅱ  %02d:%02d":"●  %02d:%02d",sec/60,sec%60));
        handler.postDelayed(this,250);
    }};
    long time(){return elapsed+(paused?0:SystemClock.elapsedRealtime()-started);}
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent i,int flags,int id){
        if(active || i==null) return START_NOT_STICKY;
        active=true;
        try{
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("capture","Game capture",NotificationManager.IMPORTANCE_LOW));
            startForeground(1,new Notification.Builder(this,"capture").setContentTitle("Tutorial recorder").setContentText("Screen and microphone capture").setSmallIcon(android.R.drawable.presence_video_online).build());
            windows=getSystemService(WindowManager.class);
            DisplayMetrics metrics=new DisplayMetrics();
            windows.getDefaultDisplay().getRealMetrics(metrics);
            int longSide=Math.max(metrics.widthPixels,metrics.heightPixels), shortSide=Math.min(metrics.widthPixels,metrics.heightPixels);
            width=(i.getBooleanExtra("landscape",true)?longSide:shortSide)/2*2;
            height=(i.getBooleanExtra("landscape",true)?shortSide:longSide)/2*2;
            dir=new File(getFilesDir(),"session-"+System.currentTimeMillis());
            if(!dir.mkdir())throw new IOException("Session directory unavailable");
            video=new File(dir,"gameplay.mp4");
            recorder=new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioEncodingBitRate(128000);
            recorder.setVideoSize(width,height);
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate(Math.min(48000000,width*height*8));
            recorder.setOutputFile(video.getPath());
            recorder.prepare();
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,i.getParcelableExtra("grant"));
            projection.registerCallback(new MediaProjection.Callback(){public void onStop(){finishRecording();}},handler);
            display=projection.createVirtualDisplay("Tutorial recorder",width,height,metrics.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,recorder.getSurface(),null,handler);
            recorder.start(); recording=true; started=SystemClock.elapsedRealtime();
            overlay();
        }catch(Exception e){message("Capture failed: "+e.getMessage());finishRecording();}
        return START_NOT_STICKY;
    }
    void message(String s){handler.post(()->Toast.makeText(this,s,Toast.LENGTH_LONG).show());}
    void overlay(){
        bar=new LinearLayout(this);
        bar.setBackgroundColor(0xee18302e);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        timer=new TextView(this);timer.setTextColor(-1);timer.setTextSize(17);timer.setPadding(18,12,18,12);bar.addView(timer);
        pause=button("Pause",()->{
            if(paused){recorder.resume();started=SystemClock.elapsedRealtime();}
            else{recorder.pause();elapsed=time();}
            paused=!paused;pause.setText(paused?"Resume":"Pause");
        });
        button("Mark",()->{if(!paused){markers.add(time());message("Step marked");}});
        button("Stop",this::finishRecording);
        expand(false);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.y=100;
        timer.setOnClickListener(v->expand(pause.getVisibility()!=View.VISIBLE));
        timer.setContentDescription("Recording controls");
        timer.setOnTouchListener(new View.OnTouchListener(){
            float x,y;int left,top;boolean drag;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==0){x=e.getRawX();y=e.getRawY();left=p.x;top=p.y;drag=false;}
                if(e.getAction()==2){
                    int dx=(int)(e.getRawX()-x),dy=(int)(e.getRawY()-y);
                    if(Math.abs(dx)+Math.abs(dy)>8)drag=true;
                    if(drag){p.x=Math.max(0,left+dx);p.y=Math.max(0,top+dy);windows.updateViewLayout(bar,p);}
                }
                if(e.getAction()==1 && !drag)v.performClick();
                return true;
            }
        });
        windows.addView(bar,p);tick.run();
    }
    Button button(String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setMinWidth(0);b.setMinimumWidth(0);b.setAllCaps(false);
        b.setOnClickListener(v->action.run());bar.addView(b);return b;
    }
    void expand(boolean open){for(int j=1;j<bar.getChildCount();j++)bar.getChildAt(j).setVisibility(open?View.VISIBLE:View.GONE);}
    void finishRecording(){
        if(finishing)return;finishing=true;
        handler.removeCallbacks(tick);
        if(bar!=null && bar.isAttachedToWindow())windows.removeView(bar);
        boolean saved=false;
        if(recording){try{recorder.stop();saved=true;}catch(RuntimeException e){message("Recording too short or interrupted");}}
        if(recorder!=null)recorder.release();
        if(display!=null)display.release();
        if(projection!=null)projection.stop();
        if(!saved){stopSelf();return;}
        new Thread(()->{
            try{
                java.nio.file.Files.write(new File(dir,"markers.json").toPath(),new JSONArray(markers).toString().getBytes("UTF-8"));
                exportZip(this,dir,false);
                message("Saved in Downloads / tutorial-recorder");
            }
            catch(Exception e){failure(this,e);message("Export failed. Reopen tutorial-recorder to retry.");}
            finally{stopSelf();}
        }).start();
    }
    static void failure(Context context,Exception e){
        android.util.Log.e("TutorialExport","Export failed",e);
        context.getSharedPreferences("exports",0).edit().putString("status","Export failed: "+e.getMessage()).apply();
    }
    static synchronized void exportZip(Context context,File dir,boolean recovery) throws Exception{
        File video=new File(dir,"gameplay.mp4");
        SharedPreferences prefs=context.getSharedPreferences("exports",0);
        if(recovery && prefs.contains(dir.getName()))return;
        File markerFile=new File(dir,"markers.json");
        JSONArray markers=markerFile.exists()?new JSONArray(new String(java.nio.file.Files.readAllBytes(markerFile.toPath()),"UTF-8")):new JSONArray();
        ContentResolver resolver=context.getContentResolver();
        int width=0,height=0;
        File voice=recovery?File.createTempFile("recovery-",".m4a",context.getCacheDir()):new File(dir,"narration.m4a");
        MediaExtractor src=new MediaExtractor();
        try{
            src.setDataSource(video.getPath());
            int track=-1;
            for(int index=0;index<src.getTrackCount();index++){
                MediaFormat format=src.getTrackFormat(index);
                String mime=format.getString(MediaFormat.KEY_MIME);
                if(mime.startsWith("audio/"))track=index;
                if(mime.startsWith("video/")){
                    width=format.getInteger(MediaFormat.KEY_WIDTH);
                    height=format.getInteger(MediaFormat.KEY_HEIGHT);
                }
            }
            if(track<0 || width==0)throw new IOException("Incomplete recording");
            src.selectTrack(track);
            MediaMuxer mux=new MediaMuxer(voice.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            try{
                int dest=mux.addTrack(src.getTrackFormat(track));mux.start();
                ByteBuffer buffer=ByteBuffer.allocateDirect(65536);
                MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
                while(true){int n=src.readSampleData(buffer,0);if(n<0)break;
                    info.set(0,n,src.getSampleTime(),0);mux.writeSampleData(dest,buffer,info);src.advance();}
                mux.stop();
            }finally{mux.release();}
        }finally{src.release();}
        JSONObject timeline=new JSONObject().put("width",width).put("height",height).put("markerTimesMs",markers);
        StringBuilder md=new StringBuilder("# Tutorial recording\n\n[Gameplay](gameplay.mp4) · [Narration](narration.m4a)\n\nThe video includes the microphone track. Mute it when using the separate narration.\n\n## Marked steps\n\n");
        for(int j=0;j<markers.length();j++)md.append("- ").append(markers.getLong(j)).append(" ms: review this action\n");
        ContentValues cv=new ContentValues();
        cv.put(MediaStore.MediaColumns.DISPLAY_NAME,dir.getName()+".zip");
        cv.put(MediaStore.MediaColumns.MIME_TYPE,"application/zip");
        cv.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/tutorial-recorder/");
        cv.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,cv);
        if(uri==null)throw new IOException("Downloads unavailable");
        try{
            try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(resolver.openOutputStream(uri)))){
                zip.setLevel(0);
                for(File f:new File[]{video,voice}){zip.putNextEntry(new ZipEntry(f==voice?"narration.m4a":"gameplay.mp4"));java.nio.file.Files.copy(f.toPath(),zip);zip.closeEntry();}
                zip.putNextEntry(new ZipEntry("tutorial.md"));zip.write(md.toString().getBytes("UTF-8"));zip.closeEntry();
                zip.putNextEntry(new ZipEntry("timeline.json"));zip.write(timeline.toString(2).getBytes("UTF-8"));zip.closeEntry();
            }
            cv.clear();cv.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(resolver.update(uri,cv,null,null)!=1)throw new IOException("Could not publish ZIP");
        }catch(Exception e){resolver.delete(uri,null,null);throw e;}
        android.util.Log.i("TutorialExport","Published "+dir.getName()+" bytes="+video.length());
        SharedPreferences.Editor saved=prefs.edit().putString("status","Saved "+dir.getName()+".zip").putString("latest",uri.toString());
        if(recovery)saved.putString(dir.getName(),uri.toString());
        saved.commit();
        voice.delete();
        if(!recovery){
            video.delete();markerFile.delete();dir.delete();
        }
    }
    public void onDestroy(){active=false;super.onDestroy();}
}

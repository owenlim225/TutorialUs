package io.tutorialrecorder.prototype;
import android.app.*;
import android.os.*;
import android.content.*;
import android.media.projection.*;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;
import android.graphics.Typeface;
import java.io.File;
import android.view.View;

public class Main extends Activity {
    Button start;
    Switch landscape;
    TextView status;
    Button open;
    static volatile boolean recovering;
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(1);
        int margin = Math.round(24 * getResources().getDisplayMetrics().density);
        page.setPadding(margin,margin*2,margin,margin);
        TextView heading = new TextView(this);
        heading.setText("Tutorial recorder");
        heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.setTextSize(30);
        page.addView(heading);
        TextView guide = new TextView(this);
        guide.setText("Choose the game orientation, start capture, then open CJC Race. Tap the floating timer for controls. Drag it to move.");
        guide.setPadding(0,margin,0,margin);
        page.addView(guide);
        landscape = new Switch(this);
        landscape.setText("Landscape gameplay");
        landscape.setChecked(true);
        page.addView(landscape);
        start = new Button(this);
        start.setText("Start recording");
        start.setOnClickListener(v -> begin());
        page.addView(start);
        TextView saved = new TextView(this);
        saved.setText("Finished recordings appear in Downloads / tutorial-recorder.");
        page.addView(saved);
        status=new TextView(this);
        page.addView(status);
        open=new Button(this);
        open.setText("Share latest ZIP");
        open.setOnClickListener(v->{
            Uri uri=Uri.parse(getSharedPreferences("exports",0).getString("latest",""));
            Intent share=new Intent(Intent.ACTION_SEND).setType("application/zip")
                .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share,"Share recording"));
        });
        page.addView(open);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
    }
    final Runnable refresh=new Runnable(){
        public void run(){
            boolean busy=Capture.active || recovering;
            start.setEnabled(!busy);
            SharedPreferences prefs=getSharedPreferences("exports",0);
            status.setText(recovering?"Recovering saved recordings…":Capture.active?"Recording or saving…":prefs.getString("status",""));
            open.setVisibility(prefs.contains("latest")?View.VISIBLE:View.GONE);
            if(busy)status.postDelayed(this,500);
        }
    };
    protected void onResume(){
        super.onResume();
        if(!Capture.active && !recovering){
            SharedPreferences prefs=getSharedPreferences("exports",0);
            File[] sessions=getFilesDir().listFiles(f->f.getName().startsWith("session-") && !prefs.contains(f.getName()) && new File(f,"gameplay.mp4").length()>0);
            android.util.Log.i("TutorialExport","Pending sessions: "+(sessions==null?0:sessions.length));
            if(sessions!=null && sessions.length>0){
                recovering=true;
                java.util.Arrays.sort(sessions);
                new Thread(()->{
                    try{
                        for(File session:sessions){
                            try{Capture.exportZip(getApplicationContext(),session,true);}
                            catch(Exception e){Capture.failure(getApplicationContext(),e);}
                        }
                    }finally{recovering=false;}
                }).start();
            }
        }
        refresh.run();
    }
    protected void onPause(){
        status.removeCallbacks(refresh);
        super.onPause();
    }
    void begin() {
        if (Capture.active) { Toast.makeText(this,"Use the floating controls to finish this session.",0).show(); return; }
        if (!Settings.canDrawOverlays(this)) {
            startActivityForResult(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName())),1);
        } else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},2);
        } else {
            startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),3);
        }
    }
    public void onRequestPermissionsResult(int code,String[] names,int[] results) {
        super.onRequestPermissionsResult(code,names,results);
        if(code==2 && results.length>0 && results[0]==0) begin();
    }
    protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code==1 && Settings.canDrawOverlays(this)) begin();
        if(code==3 && result==RESULT_OK && data!=null) {
            startForegroundService(new Intent(this,Capture.class).putExtra("grant",data).putExtra("landscape",landscape.isChecked()));
            moveTaskToBack(true);
        }
    }
}

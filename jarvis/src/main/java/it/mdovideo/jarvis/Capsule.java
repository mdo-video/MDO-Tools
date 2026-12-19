package it.mdovideo.jarvis;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.TextView;

final class Capsule {
 static volatile boolean visible;
 private static TextView view;
 private static ValueAnimator pulse;
 static void hide(){Timer.ui.post(Capsule::remove);}
 private static void remove(){
  visible=false;
  if(pulse!=null){pulse.cancel();pulse=null;}
  if(view!=null){
   try{view.getContext().getSystemService(WindowManager.class).removeViewImmediate(view);}
   catch(IllegalArgumentException ignored){}
   view=null;
  }
 }
 static void update(Context app,String title,boolean red){
  Timer.ui.post(()->{
   if(!android.provider.Settings.canDrawOverlays(app)||!app.getSystemService(android.os.PowerManager.class).isInteractive()
      ||app.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()){remove();return;}
   if(view==null){
    float d=app.getResources().getDisplayMetrics().density;
    TextView v=new TextView(app);
    v.setTextSize(17);v.setTypeface(Typeface.DEFAULT_BOLD);v.setFontFeatureSettings("tnum");
    v.setGravity(Gravity.CENTER);v.setSingleLine();v.setIncludeFontPadding(false);
    int x=Math.round(16*d),y=Math.round(9*d);v.setPadding(x,y,x,y);
    GradientDrawable bg=new GradientDrawable();bg.setColor(0xff08090b);bg.setCornerRadius(48*d);
    v.setBackground(bg);v.setText(title);
    WindowManager.LayoutParams w=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
      WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,PixelFormat.TRANSLUCENT);
    w.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;w.y=Math.round(5*d);w.alpha=0.79f;
    if(android.os.Build.VERSION.SDK_INT>=30)w.setFitInsetsTypes(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    try{app.getSystemService(WindowManager.class).addView(v,w);}
    catch(RuntimeException denied){return;}
    view=v;visible=true;
   }
   view.setText(title);
   if(!red||!ValueAnimator.areAnimatorsEnabled()){
    if(pulse!=null){pulse.cancel();pulse=null;}
    view.setTextColor(red?0xffff515b:Color.WHITE);
   }else if(pulse==null){
    view.setTextColor(0xffff515b);
    pulse=ValueAnimator.ofArgb(0xffff515b,0xffb62030);
    pulse.setDuration(500);pulse.setRepeatMode(ValueAnimator.REVERSE);pulse.setRepeatCount(ValueAnimator.INFINITE);
    pulse.addUpdateListener(a->{if(view!=null)view.setTextColor((Integer)a.getAnimatedValue());});
    pulse.start();
   }
  });
 }
}
#!/usr/bin/env python3
"""Compile the actual VisualRail entrypoint against deliberately small synthetic Android stubs.
No Android/TikTok binary, device, network, Gradle, or proprietary resource is required.
This is a behavioral fixture, not an Android renderer/device compatibility result.
"""
from pathlib import Path
import shutil, subprocess, sys, tempfile

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "extensions/tiktokglass/src/main/java/app/tiktokglass/extension/VisualRail.java"
if not SOURCE.is_file():
    raise SystemExit("Run inside the reviewed TikTokGlass source tree")

STUBS = {
"android/R.java": """package android; public final class R {public static final class id{public static final int content=1;}}""",
"android/content/Context.java": """package android.content; public class Context {}""",
"android/content/pm/PackageInfo.java": """package android.content.pm; public class PackageInfo {public String versionName="48.4.2"; public int versionCode=2024804020; public long getLongVersionCode(){return versionCode;}}""",
"android/content/pm/PackageManager.java": """package android.content.pm; public class PackageManager {public final PackageInfo info=new PackageInfo(); public PackageInfo getPackageInfo(String n,int f){return info;}}""",
"android/content/res/Resources.java": """package android.content.res; import java.util.*; public class Resources {private final Map<String,Integer> ids=new HashMap<>(); public void put(String key,int id){ids.put(key,id);} public int getIdentifier(String n,String type,String pkg){return ids.getOrDefault(n,0);}}""",
"android/os/Build.java": """package android.os; public final class Build {public static final class VERSION {public static int SDK_INT=35;}}""",
"android/os/Looper.java": """package android.os; public final class Looper {public static Looper getMainLooper(){return new Looper();}}""",
"android/os/SystemClock.java": """package android.os; public final class SystemClock {public static long time; public static long uptimeMillis(){return time;} public static void advance(long ms){time+=ms;Handler.runDue();}}""",
"android/os/Handler.java": """package android.os; import java.util.*; public final class Handler {static final Map<Runnable,Long> queue=new LinkedHashMap<>(); public Handler(Looper l){} public boolean post(Runnable r){r.run();return true;}public boolean postDelayed(Runnable r,long delay){queue.put(r,SystemClock.time+delay);return true;} public void removeCallbacks(Runnable r){queue.remove(r);} public static int pending(){return queue.size();}static void runDue(){for(Runnable r:new ArrayList<>(queue.keySet())){Long at=queue.get(r);if(at!=null&&at<=SystemClock.time){queue.remove(r);r.run();}}}}""",
"android/app/Activity.java": """package android.app;
import android.content.Context; import android.content.pm.*; import android.content.res.Resources; import android.view.*;
public class Activity extends Context {
public String pkg="com.zhiliaoapp.musically"; public boolean finishing,destroyed;
public final PackageManager pm=new PackageManager(); public final Resources resources=new Resources();
public final ViewGroup root=new ViewGroup(1);
public Activity(){String[] n={"view_rootview","nlb","h9n","ik_","h38","kgo","y_m"};for(int i=0;i<n.length;i++)resources.put(n[i],10+i);root.attach();}
public String getPackageName(){return pkg;} public PackageManager getPackageManager(){return pm;} public Resources getResources(){return resources;} public View findViewById(int id){return id==1?root:null;}
public boolean isFinishing(){return finishing;} public boolean isDestroyed(){return destroyed;}
}""",
"com/ss/android/ugc/aweme/main/MainActivity.java": """package com.ss.android.ugc.aweme.main; public class MainActivity extends android.app.Activity {}""",
"com/ss/android/ugc/aweme/detail/ui/DetailActivity.java": """package com.ss.android.ugc.aweme.detail.ui; public class DetailActivity extends android.app.Activity {}""",
"android/view/ViewParent.java": """package android.view; public interface ViewParent {}""",
"android/view/ViewOverlay.java": """package android.view; import android.graphics.drawable.Drawable; import java.util.*; public class ViewOverlay { public final List<Drawable> items=new ArrayList<>(); public int adds,removes; public void add(Drawable d){if(!items.contains(d)){items.add(d);adds++;}} public void remove(Drawable d){if(items.remove(d))removes++;}}""",
"android/view/ViewTreeObserver.java": """package android.view; import java.util.*; public class ViewTreeObserver {public interface OnGlobalLayoutListener {void onGlobalLayout();} public final List<OnGlobalLayoutListener> listeners=new ArrayList<>(); public boolean isAlive(){return true;} public void addOnGlobalLayoutListener(OnGlobalLayoutListener l){listeners.add(l);} public void removeOnGlobalLayoutListener(OnGlobalLayoutListener l){listeners.remove(l);} public void fire(){for(OnGlobalLayoutListener l:new ArrayList<>(listeners))l.onGlobalLayout();}}""",
"android/view/View.java": """package android.view; import java.util.*;
public class View implements ViewParent {
public static final int VISIBLE=0, GONE=8;
public interface OnAttachStateChangeListener{void onViewAttachedToWindow(View v);void onViewDetachedFromWindow(View v);}
private final int id; public int visibility=VISIBLE,w=100,h=100; public boolean attached; public ViewParent parent;
public final ViewOverlay overlay=new ViewOverlay(); public final ViewTreeObserver observer=new ViewTreeObserver();
public final List<OnAttachStateChangeListener> callbacks=new ArrayList<>(); public int nativeClicks; public Object nativeBackground=new Object(),nativeListener=new Object(); public boolean nativeSelected=true;
public View(int id){this.id=id;} public int getId(){return id;} public int getVisibility(){return visibility;}
public boolean isShown(){return attached && visibility==VISIBLE && (!(parent instanceof View)||((View)parent).isShown());}
public int getWidth(){return w;}public int getHeight(){return h;}public ViewParent getParent(){return parent;}
public ViewOverlay getOverlay(){return overlay;}public ViewTreeObserver getViewTreeObserver(){return observer;}
public boolean isAttachedToWindow(){return attached;} public void addOnAttachStateChangeListener(OnAttachStateChangeListener l){callbacks.add(l);}
public void removeOnAttachStateChangeListener(OnAttachStateChangeListener l){callbacks.remove(l);}
public void attach(){attached=true;for(OnAttachStateChangeListener l:new ArrayList<>(callbacks))l.onViewAttachedToWindow(this);}
public void detach(){attached=false;for(OnAttachStateChangeListener l:new ArrayList<>(callbacks))l.onViewDetachedFromWindow(this);}
public void click(){nativeClicks++;}
}""",
"android/view/ViewGroup.java": """package android.view; import java.util.*; public class ViewGroup extends View {
public final List<View> children=new ArrayList<>();public ViewGroup(int id){super(id);}
public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}
public void add(View v){v.parent=this;children.add(v);if(attached)v.attach();}
public void remove(View v){children.remove(v);v.detach();v.parent=null;}
@Override public void attach(){super.attach();for(View v:children)v.attach();}
@Override public void detach(){for(View v:children)v.detach();super.detach();}
}""",
"android/graphics/Rect.java": """package android.graphics; public class Rect {public int left,top,right,bottom;public Rect(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}public int width(){return right-left;}public int height(){return bottom-top;}public float exactCenterX(){return(left+right)/2f;}public float exactCenterY(){return(top+bottom)/2f;}}""",
"android/graphics/RectF.java": """package android.graphics; public class RectF {public float left,top,right,bottom;public void set(float l,float t,float r,float b){left=l;top=t;right=r;bottom=b;}}""",
"android/graphics/ColorFilter.java": """package android.graphics; public class ColorFilter {}""",
"android/graphics/PixelFormat.java": """package android.graphics; public class PixelFormat {public static final int TRANSLUCENT=-3;}""",
"android/graphics/Shader.java": """package android.graphics; public class Shader {public enum TileMode{CLAMP}}""",
"android/graphics/RadialGradient.java": """package android.graphics; public class RadialGradient extends Shader {public final float radius;public final int[] colors;public RadialGradient(float x,float y,float r,int[] c,float[] p,TileMode m){radius=r;colors=c.clone();}}""",
"android/graphics/LinearGradient.java": """package android.graphics; public class LinearGradient extends Shader {public LinearGradient(float x,float y,float xx,float yy,int[] c,float[] p,TileMode m){}}""",
"android/graphics/Paint.java": """package android.graphics; public class Paint {public static final int ANTI_ALIAS_FLAG=1;public enum Style{FILL,STROKE} public Shader shader;public int alpha;public Style style;public Paint(int flags){}public void setShader(Shader s){shader=s;}public void setAlpha(int a){alpha=a;}public void setColorFilter(ColorFilter f){}public void setStyle(Style s){style=s;}public void setStrokeWidth(float w){}}""",
"android/graphics/Canvas.java": """package android.graphics; public class Canvas {public int draws;public float radius;public int centerAlpha; public void drawOval(RectF p,Paint v){draws++;if(v.shader instanceof RadialGradient){RadialGradient g=(RadialGradient)v.shader;radius=g.radius;centerAlpha=(g.colors[0]>>>24)|(g.colors[1]>>>24);}}}""",
"android/graphics/drawable/Drawable.java": """package android.graphics.drawable;import android.graphics.*;public abstract class Drawable {private Rect b=new Rect(0,0,0,0);public int invalidations; public abstract void draw(Canvas c);public abstract void setAlpha(int a);public abstract void setColorFilter(ColorFilter f);public abstract int getOpacity();public void setBounds(int l,int t,int r,int bb){b=new Rect(l,t,r,bb);onBoundsChange(b);}protected void onBoundsChange(Rect b){}public Rect getBounds(){return b;}public void invalidateSelf(){invalidations++;}}""",
"app/tiktokglass/extension/GlassSettings.java": """package app.tiktokglass.extension; import android.content.Context; public final class GlassSettings {public static boolean enabled=true;public static int opacity=72,like=125,other=75,initialized;public static boolean glassEnabled(){return enabled;}public static int opacityPercent(){return opacity;}public static int likeSizePercent(){return like;}public static int otherSizePercent(){return other;}public static void initialize(Context c){initialized++;}}""",
"app/tiktokglass/extension/VisualRailFixture.java": r"""package app.tiktokglass.extension;
import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import com.ss.android.ugc.aweme.main.MainActivity;
import com.ss.android.ugc.aweme.detail.ui.DetailActivity;

public class VisualRailFixture {
static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
static class VideoViewCellRootView extends ViewGroup {VideoViewCellRootView(){super(10);}}
static final class StockDrawable extends Drawable {
public void draw(Canvas c){} public void setAlpha(int a){} public void setColorFilter(ColorFilter f){} public int getOpacity(){return -3;}
}
static final class NativeRail {
final ViewGroup rail=new ViewGroup(11);
final View[] buttons=new View[4]; final ViewGroup[] slots=new ViewGroup[4];
NativeRail(ViewGroup parent) {
parent.add(rail);
for(int i=0;i<4;i++){slots[i]=new ViewGroup(12);buttons[i]=new View(13+i);slots[i].add(buttons[i]);rail.add(slots[i]);}
}
void none(){for(View b:buttons)check(b.overlay.items.isEmpty(),"unexpected decoration");}
void painted(){for(View b:buttons)check(b.overlay.items.size()==1,"one own decoration per button");}
}
static NativeRail good(Activity a) {VideoViewCellRootView cell=new VideoViewCellRootView();a.root.add(cell);return new NativeRail(cell);}
static void fire(Activity a){android.os.SystemClock.advance(130);a.root.observer.fire();}
static void rejected(Activity a){NativeRail n=good(a);VisualRail.install(a);n.none();check(a.root.observer.listeners.isEmpty(),"unsupported host installed listener");}
public static void main(String[] args){
 MainActivity a=new MainActivity();
 NativeRail n=good(a);
 View outside=new View(13);a.root.add(outside); NativeRail mimic=new NativeRail(a.root);
 ViewGroup wrongCell=new ViewGroup(10);a.root.add(wrongCell);NativeRail wrong=new NativeRail(wrongCell);
 Object background=n.buttons[0].nativeBackground, listener=n.buttons[0].nativeListener;
 VisualRail.install(a);n.painted();mimic.none();wrong.none();check(outside.overlay.items.isEmpty(),"outside touched");
 check(a.root.observer.listeners.size()==1,"one listener");
 Drawable own=n.buttons[0].overlay.items.get(0);
 Canvas like=new Canvas(),other=new Canvas();own.draw(like);n.buttons[1].overlay.items.get(0).draw(other);
 check(like.draws==2 && other.draws==2 && like.radius>other.radius && like.radius<=50 && like.centerAlpha==0 && other.centerAlpha==0,"adjustment/clear centre");
 fire(a);VisualRail.install(a);check(a.root.observer.listeners.size()==1,"duplicate install");check(n.buttons[0].overlay.adds==1&&n.buttons[0].overlay.items.get(0)==own,"idempotence");
 for(int i=0;i<50;i++)a.root.observer.fire();
 check(android.os.Handler.pending()==1,"layout coalescing failed");
 android.os.SystemClock.advance(130);
 check(android.os.Handler.pending()==0&&n.buttons[0].overlay.adds==1,"delayed scan or idle callback leak");
 check(n.buttons[0].nativeBackground==background&&n.buttons[0].nativeListener==listener&&n.buttons[0].nativeSelected,"native state changed");n.buttons[0].click();check(n.buttons[0].nativeClicks==1,"click blocked");
 StockDrawable stock=new StockDrawable();n.buttons[0].overlay.add(stock);
 n.buttons[0].visibility=View.GONE;fire(a);check(n.buttons[0].overlay.items.size()==1&&n.buttons[0].overlay.items.get(0)==stock,"native overlay removed");
 n.buttons[0].visibility=View.VISIBLE;fire(a);check(n.buttons[0].overlay.items.size()==2,"visible rebind");
 GlassSettings.enabled=false;fire(a);check(n.buttons[0].overlay.items.size()==1&&n.buttons[0].overlay.items.get(0)==stock,"disable restore");
 GlassSettings.enabled=true;fire(a);check(n.buttons[0].overlay.items.size()==2,"enable rebind");
 a.root.observer.fire();check(android.os.Handler.pending()==1,"expected pending scan");
 a.root.detach();check(a.root.observer.listeners.isEmpty()&&n.buttons[0].overlay.items.size()==1&&android.os.Handler.pending()==0,"detach cleanup");
 a.root.attach();fire(a);check(n.buttons[0].overlay.items.size()==2&&a.root.observer.listeners.size()==1,"reattach");
 a.destroyed=true;fire(a);check(a.root.observer.listeners.isEmpty()&&n.buttons[0].overlay.items.size()==1,"destroy cleanup");
 DetailActivity d=new DetailActivity();NativeRail z=good(d);VisualRail.install(d);z.painted();
 // Wrong slot, duplicate button or incomplete shape must clear all own decorations.
 z.slots[0].add(new View(13));fire(d);z.none();
 z.slots[0].remove(z.slots[0].getChildAt(1));fire(d);z.painted();
 z.slots[0].remove(z.buttons[0]);check(z.buttons[0].overlay.items.isEmpty(),"target detach cleanup before delayed scan");fire(d);z.none();
 MainActivity bad=new MainActivity();bad.pm.info.versionName="48.4.3";rejected(bad);
 MainActivity badCode=new MainActivity();badCode.pm.info.versionCode--;rejected(badCode);
 MainActivity badPackage=new MainActivity();badPackage.pkg="com.foreign.app";rejected(badPackage);
 MainActivity missing=new MainActivity();missing.resources.put("nlb",0);rejected(missing);
 MainActivity collision=new MainActivity();collision.resources.put("ik_",14);rejected(collision);
 rejected(new Activity());
 MainActivity disabled=new MainActivity();GlassSettings.enabled=false;rejected(disabled);GlassSettings.enabled=true;
 MainActivity large=new MainActivity();NativeRail big=good(large);VisualRail.install(large);big.painted();for(int i=0;i<1810;i++)large.root.add(new View(-1));fire(large);big.none();
 check(VisualRail.clamp(0,20,100)==20&&VisualRail.clamp(1000,75,125)==125,"bounds fail");
 System.out.println("PASS VisualRail.install synthetic: exact host/version and rail ancestry, decorative geometry, native state, duplicate/missing/hidden controls, toggle/detach/recycle, bounded traversal");
}
}"""
}

with tempfile.TemporaryDirectory(prefix="tiktokglass-visual-") as td:
    temp = Path(td)
    files=[]
    for name, content in STUBS.items():
        p=temp/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content,encoding="utf-8");files.append(str(p))
    files.append(str(SOURCE))
    out=temp/"classes";out.mkdir()
    javac=shutil.which("javac")
    command=[javac] if javac else [shutil.which("java") or "java","-m","jdk.compiler/com.sun.tools.javac.Main"]
    subprocess.run(command+["-encoding","UTF-8","-source","17","-target","17","-d",str(out),*files],check=True)
    subprocess.run([shutil.which("java") or "java","-cp",str(out),"app.tiktokglass.extension.VisualRailFixture"],check=True)

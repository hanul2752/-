package kr.weathermood.app;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

/* loaded from: classes.dex */
@TargetApi(33)
final class RainGlassShader {
    private static final String SRC = "uniform float2 R;uniform float T;uniform float A;uniform float F;uniform float hasBg;\nuniform float2 bgScale;uniform float2 fogScale;uniform shader bg;uniform shader fogTex;\nfloat S(float a,float b,float t){float d=b-a;if(abs(d)<1e-4)d=d<0.?-1e-4:1e-4;float x=clamp((t-a)/d,0.,1.);return x*x*(3.-2.*x);}\nfloat3 N13(float p){float3 p3=fract(float3(p)*float3(.1031,.11369,.13787));p3+=dot(p3,p3.yzx+19.19);return fract(float3((p3.x+p3.y)*p3.z,(p3.x+p3.z)*p3.y,(p3.y+p3.z)*p3.x));}\nfloat N(float t){return fract(sin(t*12345.564)*7658.76);}\nfloat Hh(float2 p){return fract(sin(dot(p,float2(127.1,311.7)))*43758.5453);}\nfloat Saw(float b,float t){return S(0.,b,t)*S(1.,b,t);}\nfloat2 Layer(float2 uv,float t){\n float2 UV=uv;uv.y+=t*.75;\n float2 a=float2(6.,1.);float2 g=a*2.;\n float2 id=floor(uv*g);\n uv.y+=N(id.x);\n id=floor(uv*g);\n float3 n=N13(id.x*35.2+id.y*2376.1);\n float2 st=fract(uv*g)-float2(.5,0.);\n float x=n.x-.5;\n float y=UV.y*20.;\n x+=sin(y+sin(y))*(.5-abs(x))*(n.z-.5);\n x*=.7;\n float ti=fract(t+n.z);\n y=(Saw(.85,ti)-.5)*.9+.5;\n float d=length((st-float2(x,y))*a.yx);\n float drop=S(.4,.0,d);\n float r=sqrt(S(1.,y,st.y));\n float cd=abs(st.x-x);\n float trail=S(.23*r,.15*r*r,cd);\n float front=S(-.02,.02,st.y-y);\n trail*=front*r*r;\n y=fract(UV.y*10.)+(st.y-.5);\n float sm=S(.3,0.,length(st-float2(x,y)));\n return float2(drop+sm*r*front,trail);\n}\nfloat Static(float2 uv,float t){\n uv*=40.;float2 id=floor(uv);uv=fract(uv)-.5;\n float3 n=N13(id.x*107.45+id.y*3543.654);\n float d=length(uv-(n.xy-.5)*.7);\n return S(.3,0.,d)*fract(n.z*10.)*Saw(.025,fract(t+n.z));\n}\nfloat2 Drops(float2 uv,float t){\n float l0=S(-.5,1.,A)*2.;float l1=S(.25,.75,A);float l2=S(.0,.5,A);\n float2 m1=Layer(uv,t)*l1;float2 m2=Layer(uv*1.85,t)*l2;\n float c=S(.3,1.,Static(uv,t)*l0+m1.x+m2.x);\n float tr=max(m1.y*l0,m2.y*l1);\n return float2(c,tr);\n}\nhalf4 main(float2 fc){\n float2 fr=float2(fc.x,R.y-fc.y);\n float2 uv=(fr-.5*R)/R.y*.8;\n float t=T*.2;\n float2 e=float2(.0012,0.);\n float2 d=Drops(uv,t);\n float2 n=float2(Drops(uv+e,t).x-d.x,Drops(uv+e.yx,t).x-d.x);\n float m=length(n);\n float mask=S(0.,.05,d.x);\n float2 off=float2(n.x*R.x,-n.y*R.y);\n float rim=S(0.,.05,m)*(1.-S(.05,.22,m)*.5);\n float3 N3=normalize(float3(n*26.,1.));\n float s1=pow(clamp(dot(N3,normalize(float3(-.5,.65,.55))),0.,1.),26.)*S(0.,.02,m);\n float s2=pow(clamp(dot(N3,normalize(float3(.6,-.55,.5))),0.,1.),14.)*S(0.,.02,m);\n float3 dc;float fa=0.;float3 fogc=float3(0.);\n if(hasBg>.5){\n  float3 sh=float3(bg.eval((fc+off*1.5)*bgScale).r,bg.eval((fc+off*1.54)*bgScale).g,bg.eval((fc+off*1.58)*bgScale).b);\n  dc=sh*(1.-rim*.62)*1.04+s1*.85+s2*.2;\n  float mist=Hh(floor(fc*1.8));float mist2=S(.55,.9,Hh(floor(fc*.9)+7.));\n  float2 fo=fc+off*.4+(float2(mist,Hh(fc))-.5)*1.2;\n  fogc=fogTex.eval(fo*fogScale).rgb;\n  fogc=fogc*(1.+(mist-.5)*.05)+mist2*.03+.04*F;\n  float halo=S(0.,.35,d.x);\n  fa=F*(1.-S(.04,.3,d.y)*.9)*(1.-halo*.5);\n }else{\n  dc=float3(.62,.74,.80)*(1.-rim*.45)+s1*.9+s2*.2;\n }\n float da=hasBg>.5?mask:mask*clamp(.12+rim*.35+(s1+s2)*.5,0.,1.);\n float al=max(fa,da);\n float3 col=mix(fogc,dc,da/max(al,1e-4));\n col=clamp(col,0.,1.);\n return half4(half3(col*al),half(al));\n}\n";
    private BitmapShader bgShader;
    private Bitmap fog;
    private BitmapShader fogShader;
    private Bitmap source;
    private final RuntimeShader shader = new RuntimeShader("uniform float2 R;uniform float T;uniform float A;uniform float F;uniform float hasBg;\nuniform float2 bgScale;uniform float2 fogScale;uniform shader bg;uniform shader fogTex;\nfloat S(float a,float b,float t){float d=b-a;if(abs(d)<1e-4)d=d<0.?-1e-4:1e-4;float x=clamp((t-a)/d,0.,1.);return x*x*(3.-2.*x);}\nfloat3 N13(float p){float3 p3=fract(float3(p)*float3(.1031,.11369,.13787));p3+=dot(p3,p3.yzx+19.19);return fract(float3((p3.x+p3.y)*p3.z,(p3.x+p3.z)*p3.y,(p3.y+p3.z)*p3.x));}\nfloat N(float t){return fract(sin(t*12345.564)*7658.76);}\nfloat Hh(float2 p){return fract(sin(dot(p,float2(127.1,311.7)))*43758.5453);}\nfloat Saw(float b,float t){return S(0.,b,t)*S(1.,b,t);}\nfloat2 Layer(float2 uv,float t){\n float2 UV=uv;uv.y+=t*.75;\n float2 a=float2(6.,1.);float2 g=a*2.;\n float2 id=floor(uv*g);\n uv.y+=N(id.x);\n id=floor(uv*g);\n if (mod(id.y + floor(Hh(float2(id.x,13.))*2.),4.) >= 1.) return float2(0.);\n float3 n=N13(id.x*35.2+id.y*2376.1);\n float2 st=fract(uv*g)-float2(.5,0.);\n float x=n.x-.5;\n float y=UV.y*20.;\n x+=sin(y+sin(y))*(.5-abs(x))*(n.z-.5);\n x*=.7;\n float ti=fract(t+n.z);\n y=(Saw(.85,ti)-.5)*.9+.5;\n float d=length((st-float2(x,y))*a.yx);\n float drop=S(.4,.0,d);\n float r=sqrt(S(1.,y,st.y));\n float cd=abs(st.x-x);\n float trail=S(.23*r,.15*r*r,cd);\n float front=S(-.02,.02,st.y-y);\n trail*=front*r*r;\n y=fract(UV.y*10.)+(st.y-.5);\n float sm=S(.3,0.,length(st-float2(x,y)));\n return float2(drop+sm*r*front,trail);\n}\nfloat Static(float2 uv,float t){\n uv*=40.;float2 id=floor(uv);if (mod(id.y + floor(Hh(float2(id.x,31.))*2.),4.) >= 1.) return 0.;uv=fract(uv)-.5;\n float3 n=N13(id.x*107.45+id.y*3543.654);\n float d=length(uv-(n.xy-.5)*.7);\n return S(.3,0.,d)*fract(n.z*10.)*Saw(.025,fract(t+n.z));\n}\nfloat2 Drops(float2 uv,float t){\n float l0=S(-.5,1.,A)*2.;float l1=S(.25,.75,A);float l2=S(.0,.5,A);\n float2 m1=Layer(uv,t)*l1;float2 m2=Layer(uv*1.85,t)*l2;\n float c=S(.3,1.,Static(uv,t)*l0+m1.x+m2.x);\n float tr=max(m1.y*l0,m2.y*l1);\n return float2(c,tr);\n}\nhalf4 main(float2 fc){\n float2 fr=float2(fc.x,R.y-fc.y);\n float2 uv=(fr-.5*R)/R.y*.8;\n float t=T*.2;\n float2 e=float2(.0012,0.);\n float2 d=Drops(uv,t);\n float2 n=float2(Drops(uv+e,t).x-d.x,Drops(uv+e.yx,t).x-d.x);\n float m=length(n);\n float mask=S(0.,.05,d.x);\n float2 off=float2(n.x*R.x,-n.y*R.y);\n float rim=S(0.,.05,m)*(1.-S(.05,.22,m)*.5);\n float3 N3=normalize(float3(n*26.,1.));\n float s1=pow(clamp(dot(N3,normalize(float3(-.5,.65,.55))),0.,1.),26.)*S(0.,.02,m);\n float s2=pow(clamp(dot(N3,normalize(float3(.6,-.55,.5))),0.,1.),14.)*S(0.,.02,m);\n float3 dc;float fa=0.;float3 fogc=float3(0.);\n if(hasBg>.5){\n  float3 sh=float3(bg.eval((fc+off*1.5)*bgScale).r,bg.eval((fc+off*1.54)*bgScale).g,bg.eval((fc+off*1.58)*bgScale).b);\n  dc=sh*(1.-rim*.62)*1.04+s1*.85+s2*.2;\n  float mist=Hh(floor(fc*1.8));float mist2=S(.55,.9,Hh(floor(fc*.9)+7.));\n  float2 fo=fc+off*.4+(float2(mist,Hh(fc))-.5)*1.2;\n  fogc=fogTex.eval(fo*fogScale).rgb;\n  fogc=fogc*(1.+(mist-.5)*.05)+mist2*.03+.04*F;\n  float halo=S(0.,.35,d.x);\n  fa=F*(1.-S(.04,.3,d.y)*.9)*(1.-halo*.5);\n }else{\n  dc=float3(.62,.74,.80)*(1.-rim*.45)+s1*.9+s2*.2;\n }\n float da=hasBg>.5?mask:mask*clamp(.12+rim*.35+(s1+s2)*.5,0.,1.);\n float al=max(fa,da);\n float3 col=mix(fogc,dc,da/max(al,1e-4));\n col=clamp(col,0.,1.);\n return half4(half3(col*al),half(al));\n}\n");
    private final Paint paint = new Paint(2);
    private final Bitmap blank = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
    private final BitmapShader blankShader = new BitmapShader(this.blank, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);

    RainGlassShader() {
    }

    void setBackground(Bitmap bitmap) {
        if (bitmap == this.source) {
            return;
        }
        this.source = bitmap;
        this.fogShader = null;
        this.bgShader = null;
        if (this.fog != null) {
            this.fog.recycle();
            this.fog = null;
        }
        if (bitmap == null) {
            return;
        }
        this.bgShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        int i = 0;
        Bitmap bitmap2 = bitmap;
        while (i < 3) {
            Bitmap createScaledBitmap = Bitmap.createScaledBitmap(bitmap2, Math.max(4, bitmap2.getWidth() / 2), Math.max(4, bitmap2.getHeight() / 2), true);
            if (bitmap2 != bitmap) {
                bitmap2.recycle();
            }
            i++;
            bitmap2 = createScaledBitmap;
        }
        this.fog = bitmap2;
        this.fogShader = new BitmapShader(this.fog, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    void draw(Canvas canvas, float f, float f2, float f3, float f4) {
        float f5;
        boolean z = this.bgShader != null;
        this.shader.setFloatUniform("R", 400.0f, f);
        this.shader.setFloatUniform("T", (float) ((f2 * ((0.8f * f4) + 0.6f)) % 5000.0d));
        this.shader.setFloatUniform("A", f4);
        RuntimeShader runtimeShader = this.shader;
        if (z) {
            f5 = (f4 * 0.45f) + 0.25f;
            if (f3 < 0.0f) {
                f5 = 0.0f;
            }
        } else {
            f5 = 0.0f;
        }
        runtimeShader.setFloatUniform("F", f5);
        this.shader.setFloatUniform("hasBg", z ? 1.0f : 0.0f);
        this.shader.setFloatUniform("bgScale", z ? this.source.getWidth() / 400.0f : 1.0f, z ? this.source.getHeight() / f : 1.0f);
        this.shader.setFloatUniform("fogScale", z ? this.fog.getWidth() / 400.0f : 1.0f, z ? this.fog.getHeight() / f : 1.0f);
        this.shader.setInputShader("bg", z ? this.bgShader : this.blankShader);
        this.shader.setInputShader("fogTex", z ? this.fogShader : this.blankShader);
        this.paint.setShader(this.shader);
        this.paint.setAlpha(Math.min(255, Math.round(Math.abs(f3 * 255.0f))));
        canvas.drawRect(0.0f, 0.0f, 400.0f, f, this.paint);
    }

    void release() {
        this.fogShader = null;
        this.bgShader = null;
        this.source = null;
        if (this.fog != null) {
            this.fog.recycle();
            this.fog = null;
        }
    }
}

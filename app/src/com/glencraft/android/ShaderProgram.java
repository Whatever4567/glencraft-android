package com.glencraft.android;

import android.opengl.GLES20;

/** GLSL ES 2.0 programs: world (4K UHD realism) + simple coloured lines/HUD quads. */
public final class ShaderProgram {
    public final int program;
    public final int aPos;
    public final int aUV;
    public final int aShade;
    public final int uMVP;
    public final int uTex;
    public final int uFogColor;
    public final int uFogDensity;
    public final int uCamPos;
    public final int uTime;
    public final int uSunDir;
    public final int uSkyTop;
    public final int uSkyBot;
    public final int uLightWarm;
    public final int uLightCool;

    public static final String WORLD_VS =
        "uniform mat4 uMVP;\n" +
        "attribute vec3 aPos;\n" +
        "attribute vec2 aUV;\n" +
        "attribute float aShade;\n" +
        "varying vec2 vUV;\n" +
        "varying float vShade;\n" +
        "varying vec3 vWorld;\n" +
        "void main(){\n" +
        "  vUV=aUV; vShade=aShade; vWorld=aPos;\n" +
        "  gl_Position=uMVP*vec4(aPos,1.0);\n" +
        "}\n";

    public static final String WORLD_FS =
        "precision mediump float;\n" +
        "uniform sampler2D uTex;\n" +
        "uniform vec3 uFogColor;\n" +
        "uniform float uFogDensity;\n" +
        "uniform vec3 uCamPos;\n" +
        "uniform float uTime;\n" +
        "uniform vec3 uSunDir;\n" +
        "uniform vec3 uSkyTop;\n" +
        "uniform vec3 uSkyBot;\n" +
        "uniform vec3 uLightWarm;\n" +
        "uniform vec3 uLightCool;\n" +
        "varying vec2 vUV;\n" +
        "varying float vShade;\n" +
        "varying vec3 vWorld;\n" +
        "vec3 filmic(vec3 x){\n" +
        "  x=max(vec3(0.0),x-0.004);\n" +
        "  return (x*(6.2*x+0.5))/(x*(6.2*x+1.7)+0.06);\n" +
        "}\n" +
        "void main(){\n" +
        "  vec4 tex=texture2D(uTex,vUV);\n" +
        "  if(tex.a<0.1) discard;\n" +
        "  // Micro-bump / ripple for water-like blue-dominant tiles\n" +
        "  float isWater=step(0.45,tex.b-tex.r)*step(0.35,tex.b);\n" +
        "  float isCrystal=step(0.35,tex.b-tex.g)*step(0.4,tex.r);\n" +
        "  vec2 uv2=vUV;\n" +
        "  if(isWater>0.5){\n" +
        "    uv2+=0.004*vec2(sin(vWorld.x*2.0+uTime*1.6),cos(vWorld.z*2.0+uTime*1.3));\n" +
        "    tex=texture2D(uTex,uv2);\n" +
        "  }\n" +
        "  // Hemisphere lighting: warm key + cool fill scaled by baked face/AO shade\n" +
        "  float nd=clamp(vShade,0.35,1.0);\n" +
        "  vec3 hemi=mix(uLightCool,uLightWarm,nd);\n" +
        "  vec3 col=tex.rgb*hemi*nd;\n" +
        "  // Specular sheen on water & crystal\n" +
        "  vec3 view=normalize(uCamPos-vWorld);\n" +
        "  vec3 H=normalize(uSunDir+view);\n" +
        "  float spec=pow(clamp(dot(vec3(0.0,1.0,0.0),H),0.0,1.0),32.0);\n" +
        "  col+=spec*(0.35*isWater+0.55*isCrystal)*uLightWarm;\n" +
        "  // Fresnel rim\n" +
        "  float fres=pow(1.0-clamp(dot(view,vec3(0.0,1.0,0.0)),0.0,1.0),3.0);\n" +
        "  col+=fres*0.12*(isWater+isCrystal)*vec3(0.6,0.8,1.0);\n" +
        "  // Exponential distance fog into Highland horizon\n" +
        "  float dist=length(vWorld-uCamPos);\n" +
        "  float fog=1.0-exp(-uFogDensity*dist);\n" +
        "  vec3 fogCol=mix(uSkyBot,uFogColor,0.65);\n" +
        "  col=mix(col,fogCol,clamp(fog,0.0,0.92));\n" +
        "  col=filmic(col);\n" +
        "  gl_FragColor=vec4(col,tex.a);\n" +
        "}\n";

    public static final String COLOR_VS =
        "uniform mat4 uMVP;\n" +
        "attribute vec3 aPos;\n" +
        "void main(){ gl_Position=uMVP*vec4(aPos,1.0); }\n";

    public static final String COLOR_FS =
        "precision mediump float;\n" +
        "uniform vec4 uColor;\n" +
        "void main(){ gl_FragColor=uColor; }\n";

    public static final String SKY_VS =
        "uniform mat4 uMVP;\n" +
        "attribute vec3 aPos;\n" +
        "varying vec3 vDir;\n" +
        "void main(){ vDir=aPos; gl_Position=uMVP*vec4(aPos,1.0); }\n";

    public static final String SKY_FS =
        "precision mediump float;\n" +
        "uniform vec3 uSkyTop;\n" +
        "uniform vec3 uSkyBot;\n" +
        "uniform vec3 uSunDir;\n" +
        "varying vec3 vDir;\n" +
        "vec3 filmic(vec3 x){ x=max(vec3(0.0),x-0.004); return (x*(6.2*x+0.5))/(x*(6.2*x+1.7)+0.06); }\n" +
        "void main(){\n" +
        "  vec3 d=normalize(vDir);\n" +
        "  float h=clamp(d.y*0.5+0.5,0.0,1.0);\n" +
        "  vec3 col=mix(uSkyBot,uSkyTop,pow(h,0.85));\n" +
        "  float sun=pow(max(0.0,dot(d,normalize(uSunDir))),256.0);\n" +
        "  float glow=pow(max(0.0,dot(d,normalize(uSunDir))),8.0);\n" +
        "  col+=vec3(1.0,0.92,0.7)*sun*2.2;\n" +
        "  col+=vec3(1.0,0.75,0.4)*glow*0.35;\n" +
        "  col=filmic(col);\n" +
        "  gl_FragColor=vec4(col,1.0);\n" +
        "}\n";

    public int colorProgram;
    public int aPosColor;
    public int uMVPColor;
    public int uColor;

    public int skyProgram;
    public int aPosSky;
    public int uMVPSky;
    public int uSkyTopS;
    public int uSkyBotS;
    public int uSunDirS;

    public ShaderProgram() {
        program = link(WORLD_VS, WORLD_FS);
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aUV = GLES20.glGetAttribLocation(program, "aUV");
        aShade = GLES20.glGetAttribLocation(program, "aShade");
        uMVP = GLES20.glGetUniformLocation(program, "uMVP");
        uTex = GLES20.glGetUniformLocation(program, "uTex");
        uFogColor = GLES20.glGetUniformLocation(program, "uFogColor");
        uFogDensity = GLES20.glGetUniformLocation(program, "uFogDensity");
        uCamPos = GLES20.glGetUniformLocation(program, "uCamPos");
        uTime = GLES20.glGetUniformLocation(program, "uTime");
        uSunDir = GLES20.glGetUniformLocation(program, "uSunDir");
        uSkyTop = GLES20.glGetUniformLocation(program, "uSkyTop");
        uSkyBot = GLES20.glGetUniformLocation(program, "uSkyBot");
        uLightWarm = GLES20.glGetUniformLocation(program, "uLightWarm");
        uLightCool = GLES20.glGetUniformLocation(program, "uLightCool");

        colorProgram = link(COLOR_VS, COLOR_FS);
        aPosColor = GLES20.glGetAttribLocation(colorProgram, "aPos");
        uMVPColor = GLES20.glGetUniformLocation(colorProgram, "uMVP");
        uColor = GLES20.glGetUniformLocation(colorProgram, "uColor");

        skyProgram = link(SKY_VS, SKY_FS);
        aPosSky = GLES20.glGetAttribLocation(skyProgram, "aPos");
        uMVPSky = GLES20.glGetUniformLocation(skyProgram, "uMVP");
        uSkyTopS = GLES20.glGetUniformLocation(skyProgram, "uSkyTop");
        uSkyBotS = GLES20.glGetUniformLocation(skyProgram, "uSkyBot");
        uSunDirS = GLES20.glGetUniformLocation(skyProgram, "uSunDir");
    }

    private static int link(String vs, String fs) {
        int v = compile(GLES20.GL_VERTEX_SHADER, vs);
        int f = compile(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(p);
            throw new RuntimeException("Shader link: " + log);
        }
        return p;
    }

    private static int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(s);
            throw new RuntimeException("Shader compile: " + log);
        }
        return s;
    }
}

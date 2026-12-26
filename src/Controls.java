package cn.pd2547.x500;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Dial extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float level;
    private ValueAnimator spin;
    Dial(Context c) { super(c); }

    void setCount(int n) {
        setContentDescription("已选择 "+n+" 项增强功能");
        if (spin!=null) spin.cancel();
        spin=ValueAnimator.ofFloat(level,n/5f);
        spin.setDuration(360);
        spin.addUpdateListener(a->{level=(float)a.getAnimatedValue();invalidate();});
        spin.start();
    }
    private void surface(Canvas c,float r,Shader s){
        p.setShader(s);c.drawCircle(0,0,r,p);p.setShader(null);
    }
    private void ring(Canvas c,float r,int color,float width){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setColor(color);
        c.drawCircle(0,0,r,p);p.setStyle(Paint.Style.FILL);
    }
    @Override protected void onDraw(Canvas c){
        float u=Math.min(getWidth(),getHeight())/220f;
        c.translate(getWidth()/2f,getHeight()/2f-5*u);c.scale(u,u);
        for(int i=0;i<=50;i++){
            c.save();c.rotate(-135+5.4f*i);
            p.setColor(i<=level*50?0xfffafafa:0xff626262);
            p.setStrokeWidth(i%5==0?2.3f:1.4f);
            c.drawLine(0,-88,0,i%5==0?-101:-95,p);c.restore();
        }
        c.save();c.translate(5,13);
        surface(c,100,new RadialGradient(0,0,100,new int[]{0xff050505,0xeb050505,0x00000000},new float[]{0,.7f,1},Shader.TileMode.CLAMP));
        c.restore();
        surface(c,80,new LinearGradient(-55,-65,55,65,0xffcb2434,0xff380007,Shader.TileMode.CLAMP));
        surface(c,78,new SweepGradient(0,0,new int[]{0xff5b020b,0xffa71121,0xfffe364c,0xffff5361,0xffb01426,0xff5b020b},null));
        c.save();c.rotate(level*270-135);
        for(int i=0;i<58;i++){
            c.rotate(360f/58);p.setStrokeWidth(1.5f);p.setColor(0x650d0000);c.drawLine(0,-78,0,-62,p);
            p.setStrokeWidth(.8f);p.setColor(0x47ff9c99);c.drawLine(1,-78,1,-62,p);
        }
        c.restore();
        ring(c,63,0x71000000,3);
        surface(c,63,new RadialGradient(-30,-38,109,new int[]{0xffff6574,0xfffa3046,0xffe0142a,0xff900311},new float[]{0,.43f,.79f,1},Shader.TileMode.CLAMP));
        ring(c,62,0x40ff8289,1);
        ring(c,32,0xff840919,1.8f);ring(c,33.3f,0x55ff8a93,.9f);
        surface(c,31,new LinearGradient(-20,-30,23,32,0xfffc465a,0xffdc1025,Shader.TileMode.CLAMP));
        c.rotate(level*270-135);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(6);
        p.setColor(0x77000000);c.drawLine(0,-37,0,-54,p);p.setColor(Color.WHITE);c.drawLine(0,-38,0,-55,p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }
}

final class Mark extends View {
    private final int id;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Mark(Context c,int icon){
        super(c);id=icon;p.setColor(Color.WHITE);p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
    }
    protected void onDraw(Canvas c){
        float u=Math.min(getHeight(),getWidth())/((id==4||id==5)?42f:24f);
        c.translate(getWidth()/2f-12*u,getHeight()/2f-12*u);c.scale(u,u);
        switch(id){
            case 0:c.drawArc(2,2,22,22,136,268,false,p);c.drawLine(12,13,16,8,p);c.drawCircle(12,13,1,p);break;
            case 1:c.drawCircle(9,9,6.5f,p);c.drawCircle(15,15,6.5f,p);break;
            case 2:c.drawRoundRect(1,5,15,19,2,2,p);c.drawLines(new float[]{15,10,22,6,22,6,22,18,22,18,15,14},p);break;
            case 3:c.drawRoundRect(2,3,22,21,3,3,p);c.drawCircle(8,9,1.5f,p);c.drawLines(new float[]{3,18,9,13,9,13,12,16,12,16,17,11,17,11,22,16},p);break;
            case 4:c.drawLines(new float[]{12,3,12,15,7,10,12,15,12,15,17,10,4,20,20,20},p);break;
            case 5:p.setColor(0xff161616);c.drawArc(4,4,20,20,215,285,false,p);c.drawLines(new float[]{3,4,3,10,3,10,9,10},p);break;
            case 6:c.drawCircle(12,12,9.5f,p);c.drawLine(12,11.5f,12,16.5f,p);c.drawCircle(12,8,0.8f,p);break;
        }
    }
}

final class Toggle extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean checked;
    Toggle(Context c){super(c);setClickable(false);setFocusable(false);}
    boolean isChecked(){return checked;}
    void setChecked(boolean v){if(checked!=v){checked=v;invalidate();}}
    @Override public CharSequence getAccessibilityClassName(){return "android.widget.Switch";}
    @Override protected void onDraw(Canvas c){
        float u=getWidth()/52f;c.translate(0,(getHeight()-32*u)/2);c.scale(u,u);
        p.setColor(checked?Color.WHITE:0xff535355);c.drawRoundRect(0,0,52,32,16,16,p);
        p.setColor(checked?0xff141414:0xffeeeeee);c.drawCircle(checked?36:16,16,13,p);
    }
}

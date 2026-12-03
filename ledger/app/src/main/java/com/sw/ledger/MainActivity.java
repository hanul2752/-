package com.sw.ledger;
import android.app.*;import android.os.*;import android.content.*;import android.content.pm.*;import android.webkit.*;import android.graphics.drawable.Icon;
public class MainActivity extends Activity {
 WebView web;
 public void onCreate(Bundle b){super.onCreate(b);web=new WebView(this);setContentView(web);web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(false);web.addJavascriptInterface(new Bridge(),"Native");web.loadUrl("file:///android_asset/index.html");}
 class Bridge {
 @JavascriptInterface public void shortcut(String name){runOnUiThread(()->{ShortcutManager sm=getSystemService(ShortcutManager.class);if(sm.isRequestPinShortcutSupported()){ShortcutInfo s=new ShortcutInfo.Builder(MainActivity.this,"custom-ledger").setShortLabel(name).setIcon(Icon.createWithResource(MainActivity.this,android.R.drawable.ic_menu_agenda)).setIntent(new Intent(MainActivity.this,MainActivity.class).setAction(Intent.ACTION_VIEW)).build();sm.requestPinShortcut(s,null);}else new AlertDialog.Builder(MainActivity.this).setMessage("이 런처는 바로가기 생성을 지원하지 않습니다.").setPositiveButton("확인",null).show();});}
 @JavascriptInterface public void share(String content,String type){runOnUiThread(()->{Intent i=new Intent(Intent.ACTION_SEND);i.setType(type);i.putExtra(Intent.EXTRA_TEXT,content);startActivity(Intent.createChooser(i,"내보내기"));});}
 }
}

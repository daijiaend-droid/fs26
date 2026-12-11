package com.fs26.gartool;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_GAR = 1001;
    private static boolean nativeLoaded = false;
    static { try { System.loadLibrary("gartool"); nativeLoaded = true; } catch (Throwable ignored) {} }
    private native String nativeList(String archivePath);
    private native String nativeExtract(String archivePath, String entryName, String outputRoot);

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView status, detail, preview;
    private ListView listView;
    private ArrayAdapter<String> adapter;
    private EditText searchBox;
    private CheckBox textOnly;
    private String archivePath, selectedEntry;
    private String[] allEntries = new String[0], shownEntries = new String[0];
    private File outputDir;

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setPadding(dp(4),dp(7),dp(4),dp(7)); return t;
    }
    private Button btn(String s) { Button b = new Button(this); b.setText(s); b.setAllCaps(false); return b; }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        outputDir = new File(getExternalFilesDir(null), "GAR_Extracted");
        buildUi();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(16),dp(14),dp(16),dp(24)); root.setBackgroundColor(Color.rgb(245,247,250));
        scroll.addView(root);
        TextView title = label("FS26 GAR 工具",25,Color.rgb(24,35,48)); title.setTypeface(null,Typeface.BOLD); root.addView(title);
        root.addView(label("GAR 档案读取 · 目录浏览 · XML/Lua 提取与预览",14,Color.DKGRAY));
        Button open = btn("① 选择 dataS.gar"); root.addView(open);
        open.setOnClickListener(v -> { Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*"); startActivityForResult(i,PICK_GAR); });
        status = label("状态：等待选择 GAR 文件",14,Color.rgb(30,110,70)); root.addView(status);
        detail = label(nativeLoaded ? "原生 GAR 引擎：已加载（尚未验证此 FS26 样本）" : "原生 GAR 引擎：未加载；需先构建 ARM64 libgartool.so",13,Color.DKGRAY); detail.setBackgroundColor(Color.WHITE); root.addView(detail);
        TextView h = label("② 档案内部文件",18,Color.BLACK); h.setTypeface(null,Typeface.BOLD); root.addView(h);
        searchBox = new EditText(this); searchBox.setSingleLine(true); searchBox.setHint("搜索文件名，例如 vehicle 或 .xml"); root.addView(searchBox);
        textOnly = new CheckBox(this); textOnly.setText("只显示 XML / Lua 文件"); textOnly.setTextColor(Color.DKGRAY); root.addView(textOnly);
        listView = new ListView(this); listView.setDividerHeight(dp(1)); listView.setBackgroundColor(Color.WHITE); root.addView(listView,new LinearLayout.LayoutParams(-1,dp(300)));
        adapter = new ArrayAdapter<>(this,android.R.layout.simple_list_item_1); listView.setAdapter(adapter);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { applyFilter(); }
            public void afterTextChanged(Editable e) {}
        });
        textOnly.setOnCheckedChangeListener((b,checked)->applyFilter());
        listView.setOnItemClickListener((p,v,pos,id)-> { selectedEntry=shownEntries[pos]; status.setText("已选择："+selectedEntry); preview.setText("点击“提取所选文件并预览”读取文本内容。"); });
        Button extract = btn("③ 提取所选文件并预览"); root.addView(extract); extract.setOnClickListener(v -> extractSelected());
        Button extractAll = btn("④ 提取当前列表中的全部文件"); root.addView(extractAll); extractAll.setOnClickListener(v -> extractVisible());
        TextView ph = label("文件预览（XML / Lua / TXT / JSON / I3D）",17,Color.BLACK); ph.setTypeface(null,Typeface.BOLD); root.addView(ph);
        preview = label("尚未提取文件",12,Color.DKGRAY); preview.setBackgroundColor(Color.WHITE); preview.setPadding(dp(10),dp(10),dp(10),dp(10)); preview.setTextIsSelectable(true); root.addView(preview);
        root.addView(label("默认提取目录：应用专属文件目录 / GAR_Extracted。可在 Android 文件管理器中访问应用文件目录（不同系统显示方式不同）。",12,Color.GRAY));
        root.addView(label("重要：本版本只读。重新打包尚未实现；不能直接把修改后的文件写回 GAR。必须先验证 FS26 的索引、加密、填充和数据布局规则。",12,Color.rgb(150,85,20)));
        setContentView(scroll);
    }

    @Override protected void onActivityResult(int req,int result,Intent data) {
        super.onActivityResult(req,result,data);
        if(req!=PICK_GAR || result!=RESULT_OK || data==null) return;
        Uri uri=data.getData(); if(uri==null) return;
        try { getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
        status.setText("正在复制并分析 GAR（大文件可能需要几分钟）…");
        worker.execute(() -> {
            try {
                File cache = new File(getCacheDir(),"selected_dataS.gar");
                try(InputStream in=getContentResolver().openInputStream(uri); OutputStream out=new FileOutputStream(cache)) {
                    if(in==null) throw new IOException("无法打开所选文件");
                    byte[] buf=new byte[1024*1024]; int n; while((n=in.read(buf))!=-1) out.write(buf,0,n);
                }
                archivePath=cache.getAbsolutePath();
                if(!nativeLoaded) throw new IOException("原生 GAR 引擎未编译。请按 README_CN 的 NDK/Rust 步骤构建 libgartool.so。");
                String resultText=nativeList(archivePath);
                runOnUiThread(() -> showListing(resultText));
            } catch(Exception e) { runOnUiThread(()->status.setText("读取失败："+e.getMessage())); }
        });
    }

    private void showListing(String result) {
        if(result==null || !result.startsWith("OK:")) { status.setText("GAR 解析失败："+(result==null?"未知错误":result)); return; }
        String[] lines=result.split("\\n");
        allEntries=new String[Math.max(0,lines.length-1)];
        System.arraycopy(lines,1,allEntries,0,allEntries.length);
        selectedEntry=null; applyFilter();
        status.setText("目录读取成功："+allEntries.length+" 个文件条目");
        detail.setText("GAR 引擎已返回目录。请检查文件路径及实际提取结果，成功列出目录不等于所有内容均已解密验证。\n输出目录："+outputDir.getAbsolutePath());
    }

    private void applyFilter() {
        String q=searchBox==null?"":searchBox.getText().toString().trim().toLowerCase(Locale.ROOT);
        boolean only=textOnly!=null && textOnly.isChecked();
        ArrayList<String> result=new ArrayList<>();
        for(String name:allEntries) {
            String low=name.toLowerCase(Locale.ROOT);
            if(!q.isEmpty() && !low.contains(q)) continue;
            if(only && !(low.endsWith(".xml") || low.endsWith(".lua"))) continue;
            result.add(name);
        }
        shownEntries=result.toArray(new String[0]);
        if(adapter!=null) { adapter.clear(); adapter.addAll(shownEntries); adapter.notifyDataSetChanged(); }
        if(status!=null && allEntries.length>0) status.setText("显示 "+shownEntries.length+" / "+allEntries.length+" 个文件");
    }

    private void extractSelected() {
        if(archivePath==null || selectedEntry==null) { status.setText("请先选择 GAR 并点击一个内部文件"); return; }
        final String entry=selectedEntry; status.setText("正在提取："+entry);
        worker.execute(() -> {
            String r=nativeExtract(archivePath,entry,outputDir.getAbsolutePath());
            if(r==null || !r.startsWith("OK:")) { runOnUiThread(()->status.setText("提取失败："+r)); return; }
            File f=new File(r.substring(3));
            runOnUiThread(()->{
                status.setText("提取成功："+f.getAbsolutePath());
                String n=f.getName().toLowerCase(Locale.ROOT);
                if(n.endsWith(".xml") || n.endsWith(".lua") || n.endsWith(".txt") || n.endsWith(".json") || n.endsWith(".i3d")) previewFile(f);
                else preview.setText("文件已提取。该文件不是可直接显示的文本格式。\n"+f.getAbsolutePath()+"\n大小："+f.length()+" 字节");
            });
        });
    }

    private void extractVisible() {
        if(archivePath==null) { status.setText("请先选择 GAR 文件并成功读取目录"); return; }
        final String[] batch=shownEntries.clone();
        if(batch.length==0) { status.setText("当前列表没有可提取文件"); return; }
        status.setText("开始批量提取 "+batch.length+" 个文件…");
        worker.execute(() -> {
            int ok=0; String lastError="";
            for(int i=0;i<batch.length;i++) {
                String r=nativeExtract(archivePath,batch[i],outputDir.getAbsolutePath());
                if(r!=null && r.startsWith("OK:")) ok++; else lastError=String.valueOf(r);
                final int done=i+1, success=ok;
                if(done%25==0 || done==batch.length) runOnUiThread(()->status.setText("批量提取进度："+done+" / "+batch.length+"，成功 "+success));
            }
            final int success=ok; final String error=lastError;
            runOnUiThread(()->status.setText("批量提取结束：成功 "+success+" / "+batch.length+(error.isEmpty()?"":"；最后错误："+error)));
        });
    }

    private void previewFile(File f) {
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))) {
            StringBuilder b=new StringBuilder(); char[] c=new char[4096]; int n; int limit=256*1024;
            while((n=r.read(c))!=-1 && b.length()<limit) b.append(c,0,Math.min(n,limit-b.length()));
            if(f.length()>limit) b.append("\n\n[预览已截断；完整文件已保存]");
            preview.setText(b.toString());
        } catch(Exception e) { preview.setText("预览失败："+e.getMessage()); }
    }

    @Override protected void onDestroy() { super.onDestroy(); worker.shutdown(); }
}

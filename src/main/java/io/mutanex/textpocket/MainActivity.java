package io.mutanex.textpocket;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int SAVE=42;
    private static final int SURFACE=0xff1d2027, TEXT=0xfff0f0f3, MUTED=0xffaeb2c0, ACCENT=0xfffd5b67;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private EditText editor, name;
    private TextView status, count;
    private Spinner formats;
    private Button save, preview;
    private boolean busy, loading, draftReady, wrap=false;
    private int revision;
    private AtomicFile draft;
    private File pendingFile;
    private final Runnable autosave=()->persistDraft();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        draft=new AtomicFile(new File(getFilesDir(),"draft.txt"));
        pendingFile=new File(getFilesDir(),"pending-export.bin");
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(14),dp(10),dp(14),dp(10));root.setBackgroundColor(0xff101115);
        TextView title=label("TextPocket",23,TEXT); title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        root.addView(title);root.addView(label("Офлайн · UTF-8 · текст остаётся на устройстве",12,MUTED));
        LinearLayout actions=row();
        Button paste=button("Вставить",false), copy=button("Копировать",false), clear=button("Очистить",false);
        equal(actions,paste);equal(actions,copy);equal(actions,clear); root.addView(actions);
        editor=new EditText(this);
        editor.setTextColor(TEXT);editor.setHintTextColor(MUTED); editor.setHint("Вставьте или напишите текст…");
        editor.setTextSize(15);editor.setTypeface(Typeface.MONOSPACE);
        editor.setGravity(Gravity.TOP|Gravity.START);
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setHorizontallyScrolling(true); editor.setSingleLine(false);
        editor.setHorizontallyScrolling(true);
        editor.setVerticalScrollBarEnabled(true);editor.setHorizontalScrollBarEnabled(true);
        editor.setPadding(dp(12),dp(10),dp(12),dp(10));editor.setBackground(box(SURFACE));
        editor.setSaveEnabled(false);editor.setAutofillHints();editor.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        editor.setFilters(new InputFilter[]{(src,start,end,dest,ds,de)->{
            if(dest.length()-(de-ds)+(end-start)>Codec.LIMIT){
                main.post(()->say("Вставка отменена: лимит 1 000 000 символов"));return dest.subSequence(ds,de);
            }return null;
        }});
        LinearLayout.LayoutParams editParams=new LinearLayout.LayoutParams(-1,0,1); editParams.setMargins(0,dp(8),0,dp(4));root.addView(editor,editParams);
        LinearLayout counters=row();count=label("0 символов",12,MUTED);
        counters.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        Button toggle=button("Перенос: выкл",false);
        toggle.setOnClickListener(v->{wrap=!wrap;editor.setHorizontallyScrolling(!wrap);toggle.setText(wrap?"Перенос: вкл":"Перенос: выкл");});
        counters.addView(toggle);root.addView(counters);
        formats=new Spinner(this);formats.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,Codec.FORMATS));
        formats.setBackgroundTintList(ColorStateList.valueOf(ACCENT));root.addView(formats,new LinearLayout.LayoutParams(-1,dp(48)));
        name=new EditText(this);name.setSingleLine(true);name.setTextSize(14);name.setTextColor(TEXT);name.setHintTextColor(MUTED);name.setHint("Имя файла");name.setText("text");name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});root.addView(name);
        LinearLayout bottom=row();preview=button("Просмотр",false);save=button("Сохранить файл",true);equal(bottom,preview);equal(bottom,save);root.addView(bottom);
        status=label("Готово",12,MUTED);root.addView(status);
        setContentView(root);root.setFocusableInTouchMode(true);root.requestFocus();
        formats.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int pos,long id){name.setHint(pos==8?"Имя с расширением, например notes.rs":"Имя файла (."+Codec.EXT[pos]+")");}
            public void onNothingSelected(AdapterView<?> p){}
        });
        editor.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int n,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int n){
                count.setText(s.length()+" / "+Codec.LIMIT+" символов");
                if(!loading){revision++;main.removeCallbacks(autosave);main.postDelayed(autosave,1200);}
            }
            public void afterTextChanged(Editable s){}
        });
        paste.setOnClickListener(v->paste());
        copy.setOnClickListener(v->copy(editor.getText().toString()));
        clear.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("Очистить текст и локальный черновик?").setNegativeButton("Отмена",null).setPositiveButton("Очистить",(d,w)->{editor.setText("");persistDraft();}).show());
        save.setOnClickListener(v->convert(true));preview.setOnClickListener(v->convert(false));
        int initial=revision;
        worker.execute(()->{
            String restored="";
            if(draft.getBaseFile().exists()){
                try(InputStream in=draft.openRead()){restored=readBounded(in);}
                catch(IOException ignored){}
            }
            String text=restored;
            runOnUiThread(()->{
                draftReady=true; if(!isFinishing()&&revision==initial&&!text.isEmpty()){
                    loading=true;editor.setText(text);editor.setSelection(0);loading=false;status.setText("Черновик восстановлен");
                }
            });
        });
        if(state!=null&&state.getBoolean("pending")){busy=true;save.setEnabled(false);preview.setEnabled(false);}
    }
    private int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+0.5f);}
    private TextView label(String t,int size,int color){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);return v;}
    private GradientDrawable box(int color){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(10));return b;}
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private Button button(String t,boolean primary){
        Button b=new Button(this);b.setAllCaps(false);b.setText(t);b.setTextSize(13);b.setTextColor(primary?Color.BLACK:TEXT);
        b.setBackgroundTintList(ColorStateList.valueOf(primary?ACCENT:SURFACE));b.setMinHeight(dp(44));b.setPadding(dp(4),0,dp(4),0);return b;
    }
    private void equal(LinearLayout row,View v){row.addView(v,new LinearLayout.LayoutParams(0,dp(46),1));}
    private void say(String s){status.setText(s);Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void paste(){
        try{
            ClipboardManager cm=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip=cm.getPrimaryClip();
            if(clip==null||clip.getItemCount()==0){say("Буфер обмена пуст");return;}
            CharSequence raw=clip.getItemAt(0).getText();
            if(raw==null){say("В буфере нет обычного текста");return;}
            int a=editor.getSelectionStart(),b=editor.getSelectionEnd();
            if(a<0||b<0)a=b=editor.length();
            int lo=Math.min(a,b),hi=Math.max(a,b);
            if((long)editor.length()-(hi-lo)+raw.length()>Codec.LIMIT){say("Вставка отменена: текст слишком большой");return;}
            editor.getText().replace(lo,hi,raw.toString());editor.setSelection(lo+raw.length());
        }catch(RuntimeException e){say("Не удалось прочитать буфер обмена");}
    }
    private void copy(String data){
        if(data.length()>200_000){say("Большой текст лучше сохранить в файл");return;}
        try{
            ((ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("TextPocket",data));say("Скопировано");
        }catch(RuntimeException e){say("Не удалось скопировать: используйте файл");}
    }
    private void setBusy(boolean b){busy=b;save.setEnabled(!b);preview.setEnabled(!b);}
    private void convert(boolean export){
        if(busy)return;
        final int format=formats.getSelectedItemPosition();
        final String original=editor.getText().toString(), filename=name.getText().toString().trim();
        if(filename.contains("/")||filename.contains("\\")||filename.indexOf('\n')>=0||filename.indexOf('\r')>=0){say("Укажите имя без пути");return;}
        if(export&&format==8&&(!filename.contains(".")||filename.endsWith("."))){say("Укажите имя с расширением");return;}
        final String base=filename.isEmpty()?"text":filename;
        final String target=format==8||base.toLowerCase(java.util.Locale.ROOT).endsWith("."+Codec.EXT[format])?base:base+"."+Codec.EXT[format];
        setBusy(true);status.setText("Преобразование…");
        worker.execute(()->{
            try{
                String data=Codec.convert(original,format);
                if(export){
                    try(OutputStream out=new BufferedOutputStream(new FileOutputStream(pendingFile))){out.write(data.getBytes(StandardCharsets.UTF_8));}
                    runOnUiThread(()->{
                        if(isFinishing())return;
                        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(Codec.MIME[format]).putExtra(Intent.EXTRA_TITLE,target);
                        try{startActivityForResult(i,SAVE);}catch(RuntimeException e){setBusy(false);say("Не удалось открыть сохранение");}
                    });
                }else{
                    final String sample=data.length()>20000?data.substring(0,20000)+"\n\n[Показаны только первые 20 000 символов. Файл будет полным.]":data;
                    runOnUiThread(()->{if(isFinishing())return;setBusy(false);status.setText("Готово · "+data.length()+" символов результата");TextView text=label(sample,13,TEXT);text.setTypeface(Typeface.MONOSPACE);text.setTextIsSelectable(true);text.setPadding(dp(12),dp(8),dp(12),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(text);new AlertDialog.Builder(this).setTitle("Результат").setView(scroll).setPositiveButton("Закрыть",null).setNeutralButton("Копировать",(d,w)->copy(data)).show();});
                }
            }catch(Exception e){runOnUiThread(()->{if(!isFinishing()){setBusy(false);say(e instanceof IllegalArgumentException?e.getMessage():"Не удалось преобразовать текст");}});}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=SAVE)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){worker.execute(()->pendingFile.delete());setBusy(false);status.setText("Сохранение отменено");return;}
        final Uri uri=data.getData();status.setText("Запись файла…");
        worker.execute(()->{
            try(InputStream in=new BufferedInputStream(new FileInputStream(pendingFile));OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new IOException("Недоступный файл");
                byte[] buf=new byte[32768];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
                out.flush();
            }catch(Exception e){runOnUiThread(()->{setBusy(false);say("Запись не удалась. Попробуйте сохранить ещё раз.");});return;}
            pendingFile.delete();runOnUiThread(()->{setBusy(false);say("Файл сохранён");});
        });
    }
    private void persistDraft(){
        if(editor==null||(!draftReady&&revision==0))return;
        final String value=editor.getText().toString();
        worker.execute(()->{
            FileOutputStream out=null;
            try{out=draft.startWrite();out.write(value.getBytes(StandardCharsets.UTF_8));draft.finishWrite(out);}
            catch(IOException e){if(out!=null)draft.failWrite(out);}
        });
    }
    private String readBounded(InputStream in)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(b.size()+n>Codec.LIMIT*4)throw new IOException("Too large");b.write(buf,0,n);}
        String s=new String(b.toByteArray(),StandardCharsets.UTF_8);if(s.length()>Codec.LIMIT)throw new IOException("Too large");return s;
    }
    @Override protected void onPause(){main.removeCallbacks(autosave);persistDraft();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("pending",busy&&pendingFile.exists());super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){main.removeCallbacks(autosave);worker.shutdown();super.onDestroy();}
}

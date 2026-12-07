"""Adaptación local de CleanYourTV, conserva firma y paquete. No compila ni instala."""
from pathlib import Path
import sys
if len(sys.argv)!=2: raise SystemExit("Uso: python tools/patch_launcher.py RUTA_CLEANYOURTV")
base=Path(sys.argv[1])/"launcher/app/src/main/java/com/gathin/tvhome"
main=base/"MainActivity.java"; adapter=base/"AppAdapter.java"; config=base/"Config.java"
m=main.read_text(encoding="utf-8"); a=adapter.read_text(encoding="utf-8"); c=config.read_text(encoding="utf-8")
def insert(s,old,new):
    if s.count(old)!=1: raise SystemExit("Versión de CleanYourTV incompatible con ancla: "+old)
    return s.replace(old,new,1)
def upgrade_layout(m,a):
    # The original 0.3.4 patch remains intact; add actual layout reporting and grid ordering.
    if "ccSnapshotLayout()" in a and "adapter.ccSnapshotLayout();" in m:
        return m,a
    if "ccSnapshotLayout()" in a or "adapter.ccSnapshotLayout();" in m:
        raise SystemExit("Parche de disposición parcial. Revisar copia.")
    a=insert(a,"    private final List<Entry> items = new ArrayList<>();",'''    private final List<Entry> items = new ArrayList<>();
    private boolean ccLibrary;
    private void ccSnapshotLayout() {
        // Report only the visible app packages, not synthetic tiles or private data.
        java.io.File dir=ctx.getExternalFilesDir(null); if(dir==null)return;
        java.io.File target=new java.io.File(dir,"cc-layout.json"), tmp=new java.io.File(dir,"cc-layout.tmp");
        try {
            org.json.JSONObject j=new org.json.JSONObject();
            j.put("version",1);j.put("columns",dockSize);j.put("dockRow",dockRow);j.put("fillDock",fillDock);j.put("library",ccLibrary);
            java.io.File revision=new java.io.File(dir,"cc-revision");
            if(revision.isFile())try(java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader(revision))){j.put("revision",Integer.parseInt(r.readLine()));}
            org.json.JSONArray dock=new org.json.JSONArray(),grid=new org.json.JSONArray();java.util.HashSet<String> seen=new java.util.HashSet<>();
            for(int i=0;i<items.size()&&seen.size()<300;i++){
                Entry e=items.get(i);if(e.kind==Entry.EMPTY||e.kind==Entry.HOME_SETTINGS||e.pkg==null||e.pkg.equals(ctx.getPackageName())||!seen.add(e.pkg))continue;
                if(dockRow&&i<dockSize)dock.put(e.pkg);else grid.put(e.pkg);
            }
            j.put("dock",dock);j.put("grid",grid);
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(tmp)){out.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}
            if(!tmp.renameTo(target))tmp.delete();
        }catch(Exception e){tmp.delete();}
    }
    private org.json.JSONObject ccOrderConfig(){
        java.io.File dir=ctx.getExternalFilesDir(null);if(dir==null)return null;
        java.io.File file=new java.io.File(dir,"config.json");if(!file.isFile()||file.length()>65536)return null;
        try(java.io.BufferedReader r=new java.io.BufferedReader(new java.io.FileReader(file))){
            StringBuilder b=new StringBuilder();String line;while((line=r.readLine())!=null)b.append(line);return new org.json.JSONObject(b.toString());
        }catch(Exception e){return null;}
    }''')
    a=insert(a,"        this.ctx = ctx;","        this.ctx = ctx;\n        this.ccLibrary = cfg.appLibrary;")
    a=insert(a,"        Collections.sort(fresh, (a, b) -> {",'''        org.json.JSONObject remote=ccOrderConfig();
        String orderToken=remote==null?"":remote.optString("cc_order_token","");
        android.content.SharedPreferences orderPrefs=ctx.getSharedPreferences("cc_remote_order",Context.MODE_PRIVATE);
        org.json.JSONArray orderList=remote==null?null:remote.optJSONArray("cc_grid_order");
        boolean remotePending=orderList!=null&&orderToken.matches("[a-zA-Z0-9-]{1,64}")&&!orderToken.equals(orderPrefs.getString("token",""));
        java.util.Map<String,Integer> remoteRanks=new java.util.HashMap<>();
        if(remotePending){savedRanks=Collections.emptyMap();savedDocked=-1;for(int i=0;i<orderList.length();i++)remoteRanks.put(orderList.optString(i),i);}
        Collections.sort(fresh, (a, b) -> {''')
    a=insert(a,"            // Cards come right after the configured dock apps, before the alphabetical grid.",'''            if(remotePending){
                Integer ra=remoteRanks.get(a.pkg),rb=remoteRanks.get(b.pkg);
                if(ra!=null||rb!=null){if(ra==null)return 1;if(rb==null)return -1;int cmp=Integer.compare(ra,rb);if(cmp!=0)return cmp;}
            }
            // Cards come right after the configured dock apps, before the alphabetical grid.''')
    a=insert(a,"        // Retain the optional Default-home tile until dependent tile-ordering work is merged.",'''        if(remotePending){
            java.util.List<String> keys=new java.util.ArrayList<>();
            for(Entry entry:fresh)keys.add(entry.component.flattenToShortString());
            int count=0;while(count<fresh.size()&&favourites.contains(fresh.get(count).pkg)&&count<dockSize)count++;
            Order remoteOrder=new Order(Order.dockKey(favourites),keys,fillDock?-1:count);
            if(Order.save(Order.file(ctx),remoteOrder)){
                setSavedOrder(Order.ranks(remoteOrder,favourites),Order.docked(remoteOrder,favourites));
                orderPrefs.edit().putString("token",orderToken).apply();
            }
        }
        // Retain the optional Default-home tile until dependent tile-ordering work is merged.''')
    a=insert(a,"        items.addAll(fresh);\n        notifyDataSetChanged();","        items.addAll(fresh);\n        notifyDataSetChanged();\n        ccSnapshotLayout();")
    # Package-private so MainActivity can report a completed native reorder.
    a=insert(a,"    private void ccSnapshotLayout() {","    void ccSnapshotLayout() {")
    m=insert(m,"        if (fillDockLeavesSlots) reloadTiles();   // the empty dock slots left out while reordering come back","        if (fillDockLeavesSlots) reloadTiles();   // the empty dock slots left out while reordering come back\n        else adapter.ccSnapshotLayout();")
    return m,a
def upgrade_online_clock():
    scene=base/"ClockScene.java"
    s=scene.read_text(encoding="utf-8")
    if "ccUpdateClockOnline()" not in s:
        s=insert(s,"    private final Handler handler = new Handler(Looper.getMainLooper());","    private final Handler handler = new Handler(Looper.getMainLooper());\n    private CcOnlineWallpaper ccClockOnline;\n    private boolean ccClockLoading, ccClockShown, ccClockActive;\n    private void ccUpdateClockOnline() {\n        if (!ccClockActive || ccClockLoading || ccClockOnline == null) return;\n        final CcOnlineWallpaper online = ccClockOnline;\n        final boolean need = !ccClockShown;\n        if (!online.ready(need)) return;\n        final int epoch = online.epoch();\n        final Resources res = wallpaperRes;\n        final int shade = wallpaperShade;\n        ccClockLoading = true;\n        new Thread(() -> {\n            CcOnlineWallpaper.Candidate candidate = online.load(need, epoch);\n            Bitmap bmp = null;\n            if (candidate != null && CcOnlineWallpaper.safeImage(candidate.file)) {\n                try {\n                    BitmapFactory.Options options = new BitmapFactory.Options();\n                    options.inPreferredConfig = Bitmap.Config.RGB_565;\n                    options.inPreferredColorSpace = android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB);\n                    bmp = BitmapFactory.decodeFile(candidate.file.getPath(), options);\n                } catch (Exception | OutOfMemoryError ignored) {}\n            }\n            final Bitmap result = bmp;\n            if (!online.valid(epoch)) {\n                if (result != null) result.recycle();\n                online.discard(candidate);\n                handler.post(() -> ccClockLoading = false);\n                return;\n            }\n            handler.post(() -> {\n                ccClockLoading = false;\n                if (!ccClockActive || !online.valid(epoch)) {\n                    if (result != null) result.recycle();\n                    online.discard(candidate);\n                    return;\n                }\n                if (candidate == null) return;\n                if (result == null) { online.failed(candidate); return; }\n                if (!online.accept(candidate, epoch)) { result.recycle(); return; }\n                wallpaperGeneration++;\n                wallpaperShown = true;\n                ccClockShown = true;\n                ambient.setBackground(null);\n                ambient.setImageDrawable(new LayerDrawable(new Drawable[]{\n                        new BitmapDrawable(res, result), new ColorDrawable(shade)}));\n            });\n        }, \"cc-clock-online\").start();\n    }")
        s=insert(s,"            advanceWallpaper();","            if (ccClockOnline != null) ccUpdateClockOnline();\n            else advanceWallpaper();")
        s=insert(s,"    void start() {","    void start() {\n        ccClockActive = true;\n        if (ccClockOnline != null) ccClockOnline.start();")
        s=insert(s,"        if (wallpaperFile != null && !wallpaperShown) loadWallpaper();","        if (wallpaperFile != null && !wallpaperShown) loadWallpaper();\n        ccUpdateClockOnline();")
        s=insert(s,"    void stop() {","    void stop() {\n        ccClockActive = false;\n        if (ccClockOnline != null) ccClockOnline.stop();")
        s=insert(s,"        if (!cfg.clockWallpaper) return;","        ccClockOnline = CcOnlineWallpaper.create(ctx, cfg.clockWallpaper, true);\n        if (!cfg.clockWallpaper) return;")
    return scene,s

def upgrade_bluetooth(m):
    if "ccBluetoothPill" in m:return m
    m=insert(m,"        View btnSettings = findViewById(R.id.btnSettings);","""        View btnSettings = findViewById(R.id.btnSettings);
        final TextView ccBluetoothPill = new TextView(this,null,0,R.style.TopButton);
        ccBluetoothPill.setText("Bluetooth");
        ccBluetoothPill.setContentDescription("Bluetooth");
        ccBluetoothPill.setCompoundDrawablesRelativeWithIntrinsicBounds(new CcBluetooth.Icon(),null,null,null);
        ccBluetoothPill.setNextFocusDownId(R.id.grid);
        ccBluetoothPill.setOnClickListener(v -> CcBluetooth.show(this,ccBluetoothPill));
        LinearLayout ccBar=(LinearLayout)btnSettings.getParent();
        LinearLayout.LayoutParams ccParams=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        if(btnSettings.getLayoutParams() instanceof LinearLayout.LayoutParams)ccParams=new LinearLayout.LayoutParams((LinearLayout.LayoutParams)btnSettings.getLayoutParams());
        ccBar.addView(ccBluetoothPill,ccBar.indexOfChild(btnSettings),ccParams);""")
    m=insert(m,"        btnSettings.setOnKeyListener(pillKeys);","        btnSettings.setOnKeyListener(pillKeys);\n        ccBluetoothPill.setOnKeyListener(pillKeys);")
    m=insert(m,"Arrays.asList(btnInputs, btnWifi, btnVpn, btnReorder, btnLibraryTop, btnSettings)","Arrays.asList(btnInputs, btnWifi, btnVpn, btnReorder, btnLibraryTop, ccBluetoothPill, btnSettings)")
    return m

def upgrade_online_timing(s,clock):
    if clock:
        if "ccClockTimer" in s:return s
        s=insert(s,"    private CcOnlineWallpaper ccClockOnline;","""    private CcOnlineWallpaper ccClockOnline;
    private final Runnable ccClockTimer = new Runnable(){
        public void run(){if(!ccClockActive || ccClockOnline==null)return;ccUpdateClockOnline();handler.postDelayed(this,5000);}
    };""")
        s=insert(s,"        ccUpdateClockOnline();\n    }\n\n    void stop()","        ccUpdateClockOnline();\n        handler.removeCallbacks(ccClockTimer);\n        if(ccClockOnline!=null)handler.postDelayed(ccClockTimer,5000);\n    }\n\n    void stop()")
        s=insert(s,"        ccClockActive = false;","        ccClockActive = false;\n        handler.removeCallbacks(ccClockTimer);")
    else:
        if "ccHomeTimer" in s:return s
        s=insert(s,"    private final CcOnlineWallpaper ccOnline;","""    private final CcOnlineWallpaper ccOnline;
    private final android.os.Handler ccHomeHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable ccHomeTimer=new Runnable(){
        public void run(){if(!active || closed || ccOnline==null)return;ccUpdateOnline();ccHomeHandler.postDelayed(this,5000);}
    };""")
        s=insert(s,"        if (ccOnline != null) ccOnline.start();","        if (ccOnline != null) {ccOnline.start();ccHomeHandler.removeCallbacks(ccHomeTimer);ccHomeHandler.postDelayed(ccHomeTimer,5000);}")
        if s.count("        if (ccOnline != null) ccOnline.stop();")!=2:raise SystemExit("Unexpected online wallpaper lifecycle")
        s=s.replace("        if (ccOnline != null) ccOnline.stop();","        ccHomeHandler.removeCallbacks(ccHomeTimer);\n        if (ccOnline != null) ccOnline.stop();")
    return s

def upgrade_wallpaper_fade(s,clock):
    # Independent image layers keep centerCrop correct even when aspect ratios differ.
    if "private final CcWallpaperFade ccFade" in s:
        return s
    if clock:
        s=insert(s,"    private CcOnlineWallpaper ccClockOnline;","    private CcOnlineWallpaper ccClockOnline;\n    private final CcWallpaperFade ccFade = new CcWallpaperFade();")
        if s.count("ambient.setImageDrawable(new LayerDrawable(")!=2:
            raise SystemExit("Unexpected clock wallpaper renderer")
        s=s.replace("ambient.setImageDrawable(new LayerDrawable(","ccFade.show(ambient, new LayerDrawable(")
        s=insert(s,"        ccClockActive = false;","        ccClockActive = false;\n        ccFade.finish();")
    else:
        s=insert(s,"    private final CcOnlineWallpaper ccOnline;","    private final CcOnlineWallpaper ccOnline;\n    private final CcWallpaperFade ccFade = new CcWallpaperFade();")
        s=insert(s,"        Bitmap old = current;\n        current = bitmap;","        current = bitmap;")
        s=insert(s,"        image.setImageBitmap(bitmap);","        ccFade.show(image, new android.graphics.drawable.BitmapDrawable(image.getResources(), bitmap));")
        s=insert(s,"        if (old != null && old != bitmap) image.postDelayed(old::recycle, 500);","        // The fade owns the previous drawable until completion.")
        if s.count("        if (ccOnline != null) ccOnline.stop();")!=2:
            raise SystemExit("Unexpected Home wallpaper lifecycle")
        s=s.replace("        if (ccOnline != null) ccOnline.stop();","        ccFade.finish();\n        if (ccOnline != null) ccOnline.stop();")
        if "void releaseForMemoryPressure()" in s:
            s=insert(s,"    void releaseForMemoryPressure() {","    void releaseForMemoryPressure() {\n        ccFade.finish();")
    return s

def upgrade_online_wallpaper():
    # Keep upstream's renderer, existing decode executor and Home lifecycle.
    player=base/"WallpaperPlayer.java"
    manifest=base.parents[3]/"AndroidManifest.xml"
    helper=base/"CcOnlineWallpaper.java"
    s=player.read_text(encoding="utf-8")
    xml=manifest.read_text(encoding="utf-8")
    if "ccUpdateOnline()" not in s:
        s=insert(s,"    private final FrameLayout root;",'''    private final FrameLayout root;
    private final CcOnlineWallpaper ccOnline;
    private boolean ccDisplayed;
    private void ccUpdateOnline() {
        if (!active || closed || loading || ccOnline == null) return;
        final boolean need = !ccDisplayed || current == null;
        if (!ccOnline.ready(need)) return;
        final int epoch = ccOnline.epoch();
        loading = true;
        decoder.execute(() -> {
            CcOnlineWallpaper.Candidate candidate = ccOnline.load(need, epoch);
            Bitmap bitmap = candidate == null || !CcOnlineWallpaper.safeImage(candidate.file)
                    ? null : decode(candidate.file);
            root.post(() -> {
                loading = false;
                if (closed || !active || !ccOnline.valid(epoch)) {
                    if (bitmap != null) bitmap.recycle();
                    ccOnline.discard(candidate);
                    return;
                }
                if (candidate == null) return; // keep the previous wallpaper
                if (bitmap == null) { ccOnline.failed(candidate); return; }
                if (!ccOnline.accept(candidate, epoch)) { bitmap.recycle(); return; }
                show(bitmap);
                ccDisplayed = true;
                if (caption != null) { caption.animate().cancel(); caption.setAlpha(0f); }
            });
        });
    }''')
        s=insert(s,"        this.root = root;","        this.root = root;\n        ccOnline = CcOnlineWallpaper.create(context, config.wallpaperEnabled);")
        s=insert(s,"        if (config.wallpaperEnabled && !files.isEmpty()) {","        if (config.wallpaperEnabled && (!files.isEmpty() || ccOnline != null)) {")
        s=insert(s,"    void start() {\n        active = true;","    void start() {\n        active = true;\n        if (ccOnline != null) ccOnline.start();")
        s=insert(s,"    void stop() {\n        active = false;","    void stop() {\n        active = false;\n        if (ccOnline != null) ccOnline.stop();")
        s=insert(s,"    void close() {\n        active = false;","    void close() {\n        active = false;\n        if (ccOnline != null) ccOnline.stop();")
        s=insert(s,"    void update() {\n        if (!active","    void update() {\n        if (ccOnline != null) { ccUpdateOnline(); return; }\n        if (!active")
    if 'android.permission.BLUETOOTH_ADMIN' not in xml:
        xml=insert(xml,'    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />','    <uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />')
    if 'android:name="android.permission.BLUETOOTH"' not in xml:
        xml=insert(xml,'    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />','    <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />')
    if 'android.permission.INTERNET' not in xml:
        xml=insert(xml,'    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />','    <uses-permission android:name="android.permission.INTERNET" />\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />')
    code=(Path(__file__).parent/"launcher/CcOnlineWallpaper.java").read_text(encoding="utf-8")
    scene,clock=upgrade_online_clock()
    s=upgrade_online_timing(s,False)
    clock=upgrade_online_timing(clock,True)
    s=upgrade_wallpaper_fade(s,False)
    clock=upgrade_wallpaper_fade(clock,True)
    fade=(Path(__file__).parent/"launcher/CcWallpaperFade.java").read_text(encoding="utf-8")
    # Validate all anchors before writing these files.
    player.write_text(s,encoding="utf-8")
    manifest.write_text(xml,encoding="utf-8")
    helper.write_text(code,encoding="utf-8")
    (base/"CcWallpaperFade.java").write_text(fade,encoding="utf-8")
    (base/"CcBluetooth.java").write_text((Path(__file__).parent/"launcher/CcBluetooth.java").read_text(encoding="utf-8"),encoding="utf-8")
    scene.write_text(clock,encoding="utf-8")

if "ccAppliedMarker" in m and "cc_hidden_apps" in c and "ccCustomIcon" in a:
    m,a=upgrade_layout(m,a)
    m=upgrade_bluetooth(m)
    upgrade_online_wallpaper()
    main.write_text(m,encoding="utf-8");adapter.write_text(a,encoding="utf-8")
    print("Parche 0.3.8 de disposición aplicado o ya presente");sys.exit(0)
if ("ccRevision" in m) != ("ccCustomIcon" in a): raise SystemExit("Parche previo parcial. Revisar git diff.")
if "ccAppliedMarker" in m or "cc_hidden_apps" in c: raise SystemExit("Parche 0.3.4 parcial. Revisar git diff.")
if "ccRevision" not in m:
    m=insert(m,"    private final Handler handler = new Handler(Looper.getMainLooper());",'''    private final Handler handler = new Handler(Looper.getMainLooper());
        private String ccRevision = "";
        private String ccReadRevision() {
            java.io.File dir = getExternalFilesDir(null);
            if (dir == null) return "";
            java.io.File f = new java.io.File(dir, "cc-revision");
            if (!f.isFile()) return "";
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader(f))) {
                String s = r.readLine(); return s == null ? "" : s;
            } catch (java.io.IOException e) { return ""; }
        }
        private final Runnable ccWatch = new Runnable() {
            public void run() {
                if (!ccReadRevision().equals(ccRevision)) { recreate(); return; }
                handler.postDelayed(this, 3000);
            }
        };''')
    m=insert(m,"        super.onCreate(savedInstanceState);","        super.onCreate(savedInstanceState);\n        ccRevision = ccReadRevision();")
    m=insert(m,"        super.onResume();","        super.onResume();\n        handler.removeCallbacks(ccWatch);\n        handler.post(ccWatch);")
    m=insert(m,"        super.onPause();","        handler.removeCallbacks(ccWatch);\n        super.onPause();")
    a=insert(a,"            Drawable icon = banner == null ? ri.loadIcon(pm) : null;",'''            Drawable icon = banner == null ? ri.loadIcon(pm) : null;
                Drawable ccCustomIcon = ccCustomIcon(pkg);
                if (ccCustomIcon != null) { banner = null; icon = ccCustomIcon; }''')
    a=insert(a,"    private Drawable bundledBanner(String name) {",'''    private Drawable ccCustomIcon(String pkg) {
            if (!pkg.matches("[a-zA-Z0-9_.]+")) return null;
            java.io.File dir = ctx.getExternalFilesDir(null);
            if (dir == null) return null;
            java.io.File file = new java.io.File(dir, "cc-icons/" + pkg + ".png");
            if (!file.isFile() || file.length() > 420000) return null;
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(file.getPath(), options);
            if (options.outWidth < 1 || options.outHeight < 1 || options.outWidth > 256 || options.outHeight > 256) return null;
            options.inJustDecodeBounds = false;
            android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(file.getPath(), options);
            return bitmap == null ? null : new android.graphics.drawable.BitmapDrawable(ctx.getResources(), bitmap);
        }
    
        private Drawable bundledBanner(String name) {''')
# Acknowledge the revision after Home has loaded the configuration; do not interrupt other apps.
m=insert(m,"private String ccRevision = \"\";",'''private String ccRevision = "";
    private void ccAppliedMarker() {
        if (!ccRevision.matches("[0-9]+") || !ccReadRevision().equals(ccRevision)) return;
        java.io.File dir = getExternalFilesDir(null);
        if (dir == null) return;
        java.io.File target = new java.io.File(dir, "cc-applied");
        java.io.File temp = new java.io.File(dir, "cc-applied.tmp");
        try {
            org.json.JSONObject j = new org.json.JSONObject();
            j.put("revision", Integer.parseInt(ccRevision));
            j.put("columns", COLUMNS);
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
                out.write(j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            if (!temp.renameTo(target)) temp.delete();
        } catch (Exception e) { temp.delete(); }
    }''')
m=insert(m,"        restartIdleClock();\n        promptsPaused = false;","        ccAppliedMarker();\n        restartIdleClock();\n        promptsPaused = false;")
# Remote visibility is additive to the original hidden list, not a replacement.
c=insert(c,'            hidden = stringList(json, "hidden_apps", hidden);','''            hidden = new ArrayList<>(stringList(json, "hidden_apps", hidden));
            for (String ccHidden : stringList(json, "cc_hidden_apps", Collections.emptyList()))
                if (!hidden.contains(ccHidden)) hidden.add(ccHidden);''')
# Explicit remote columns take precedence over a stale local column preference when managed.
c=insert(c,'        if (chosenColumns >= 4 && chosenColumns <= 7) columns = chosenColumns;', '''        if (chosenColumns >= 4 && chosenColumns <= 7) columns = chosenColumns;
        if (json != null && json.has("columns") && dir != null && new File(dir, "cc-revision").isFile())
            columns = integer(json, "columns", columns, 1, 8);''')
m,a=upgrade_layout(m,a)
m=upgrade_bluetooth(m)
upgrade_online_wallpaper()
main.write_text(m,encoding="utf-8");adapter.write_text(a,encoding="utf-8");config.write_text(c,encoding="utf-8")
print("Parche aplicado. Revisa git diff y compila con el wrapper original.")

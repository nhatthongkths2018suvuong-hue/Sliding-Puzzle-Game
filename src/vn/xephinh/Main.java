package vn.xephinh;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;

public class Main extends Activity {
    static final int C = 3, R = 5, N = C * R, E = N;    // E: ô lẻ phía trên ô đầu tiên
    final int[] tiles = new int[N + 1];      // tiles[ô] = mảnh; mảnh E là ô trống
    final Handler handler = new Handler();
    Bitmap pic;
    Board board;
    TextView clock;
    File dir;
    List<File> images = new ArrayList<File>();
    int index, moves;
    long elapsed, startedAt;
    boolean running, won;
    long wonAt;
    final Runnable congrats = new Runnable() { public void run() { if (!isFinishing()) showWin(); } };
    boolean best;

    final Runnable tick = new Runnable() {
        public void run() { showStatus(); if (running) handler.postDelayed(this, 200); }
    };

    public void onCreate(Bundle b) {
        super.onCreate(b);
        dir = new File(Environment.getExternalStorageDirectory(), "XepHinh");
        // Ghi lỗi làm thoát game vào XepHinh/loi.txt
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    java.io.PrintWriter w = new java.io.PrintWriter(new java.io.FileWriter(new File(dir, "loi.txt"), true));
                    w.println(new Date() + " | Android " + Build.VERSION.RELEASE + " | " + Build.MODEL);
                    e.printStackTrace(w);
                    w.close();
                } catch (Throwable ignored) { }
                if (old != null) old.uncaughtException(t, e);
            }
        });
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        LinearLayout bar = new LinearLayout(this);
        button(bar, "Chơi lại").setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { newGame(); }
        });
        button(bar, "Đổi ảnh").setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                scan();
                if (images.isEmpty()) { help(); return; }
                index = (index + 1) % images.size();
                loadImage(); newGame();
            }
        });
        button(bar, "Kỷ lục").setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showRecords(); }
        });
        root.addView(bar);
        board = new Board(this);
        root.addView(board, new LinearLayout.LayoutParams(-1, 0, 1));
        clock = new TextView(this);
        clock.setTextSize(20);
        clock.setGravity(Gravity.CENTER);
        clock.setPadding(0, 16, 0, 16);
        root.addView(clock);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != 0)
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 1);
        start();
    }

    public void onRequestPermissionsResult(int r, String[] p, int[] g) { start(); }

    Button button(LinearLayout bar, String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(12);
        b.setAllCaps(false);
        bar.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    void start() {
        dir.mkdirs();
        scan();
        loadImage();
        newGame();
    }

    void scan() {
        images.clear();
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files)
            if (f.getName().toLowerCase(Locale.US).matches(".*\\.(jpg|jpeg|png|webp|bmp)")) images.add(f);
        Collections.sort(images);
    }

    void help() {
        new AlertDialog.Builder(this).setTitle("Chưa có ảnh")
            .setMessage("Hãy chép ảnh (jpg, png) vào thư mục:\n" + dir.getAbsolutePath()
                + "\nvà cho phép ứng dụng truy cập bộ nhớ. Sau đó bấm Đổi ảnh.")
            .setPositiveButton("OK", null).show();
    }

    // Đọc ảnh, xoay theo EXIF, cắt giữa theo tỉ lệ 3:5
    void loadImage() {
        pic = Bitmap.createBitmap(600, 1000, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(pic);
        Bitmap src = null;
        if (!images.isEmpty()) try {
            index %= images.size();
            String path = images.get(index).getAbsolutePath();
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2000) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            src = BitmapFactory.decodeFile(path, o);
            int e = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            int deg = e == 6 ? 90 : e == 3 ? 180 : e == 8 ? 270 : 0;
            if (src != null && deg != 0) {
                Matrix m = new Matrix();
                m.postRotate(deg);
                src = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
            }
        } catch (Throwable ex) {
            Toast.makeText(this, "Không đọc được ảnh", Toast.LENGTH_SHORT).show();
        }
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        if (src != null) {
            float s = Math.max(600f / src.getWidth(), 1000f / src.getHeight());
            Matrix m = new Matrix();
            m.postScale(s, s);
            m.postTranslate((600 - src.getWidth() * s) / 2, (1000 - src.getHeight() * s) / 2);
            c.drawBitmap(src, m, p);
        } else {   // ảnh mẫu có đánh số khi thư mục trống
            p.setTextSize(90);
            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < N; i++) {
                int x = i % C * 200, y = i / C * 200;
                p.setColor(Color.HSVToColor(new float[]{i * 24, 0.6f, 0.8f}));
                c.drawRect(x, y, x + 200, y + 200, p);
                p.setColor(Color.WHITE);
                c.drawText("" + (i + 1), x + 100, y + 132, p);
            }
            Toast.makeText(this, "Chép ảnh vào: " + dir, Toast.LENGTH_LONG).show();
        }
    }

    // Xáo bằng các bước đi hợp lệ nên luôn giải được, rồi đưa ô trống về góc trên trái
    void newGame() {
        stop();
        handler.removeCallbacks(congrats);
        Random rnd = new Random();
        do {
            for (int i = 0; i <= N; i++) tiles[i] = i;
            int blank = E;
            for (int i = 0; i < 1000; i++) blank = slide(blank, rnd.nextInt(N + 1));
            blank = slide(blank, row(blank) < 0 ? E : row(blank) * C);   // về cột đầu
            slide(blank, E);                                             // lên ô lẻ
        } while (solved());
        elapsed = 0; moves = 0; won = false;
        showStatus();
        board.invalidate();
    }

    static int row(int i) { return i == E ? -1 : i / C; }
    static int col(int i) { return i == E ? 0 : i % C; }
    static int at(int c, int r) { return r < 0 ? E : r * C + c; }

    // Trượt cả dãy từ ô t về phía ô trống; trả về vị trí trống mới
    int slide(int blank, int t) {
        if (row(t) != row(blank) && col(t) != col(blank)) return blank;
        while (blank != t) {
            int c = col(blank), r = row(blank);
            int next = at(c + Integer.signum(col(t) - c), r + Integer.signum(row(t) - r));
            tiles[blank] = tiles[next];
            tiles[next] = E;
            blank = next;
        }
        return blank;
    }

    boolean solved() {
        for (int i = 0; i <= N; i++) if (tiles[i] != i) return false;
        return true;
    }

    void tap(int t) {
        if (won) return;
        int blank = 0;
        while (tiles[blank] != E) blank++;
        if (slide(blank, t) == blank) return;
        moves++;
        if (!running) resumeClock();
        if (solved()) win();
        showStatus();
        board.invalidate();
    }

    void resumeClock() {
        running = true;
        startedAt = SystemClock.elapsedRealtime();
        handler.post(tick);
    }

    void stop() {
        if (running) elapsed += SystemClock.elapsedRealtime() - startedAt;
        running = false;
        handler.removeCallbacks(tick);
    }

    protected void onPause() { super.onPause(); stop(); }

    protected void onDestroy() { handler.removeCallbacks(congrats); super.onDestroy(); }

    protected void onResume() {
        super.onResume();
        if (moves > 0 && !won && !running) resumeClock();
    }

    static String format(long ms) {
        return String.format(Locale.US, "%02d:%02d.%d", ms / 60000, ms / 1000 % 60, ms / 100 % 10);
    }

    // Mỗi dòng: thời_gian|số_bước|ngày|tên_ảnh ; danh sách đã sắp xếp
    List<String> records() {
        String s = getSharedPreferences("kl15", 0).getString("list", "");
        List<String> l = new ArrayList<String>();
        for (String line : s.split("\n"))   // bỏ dòng trống do Android thêm khi lưu
            if (line.trim().matches("\\d+\\|.*")) l.add(line.trim());
        return l;
    }

    static long time(String line) { return Long.parseLong(line.substring(0, line.indexOf('|'))); }

    void showStatus() {
        long now = elapsed + (running ? SystemClock.elapsedRealtime() - startedAt : 0);
        List<String> l = records();
        clock.setText("⏱ " + format(now) + "   Bước: " + moves
            + "\nKỷ lục: " + (l.isEmpty() ? "--" : format(time(l.get(0)))));
    }

    void win() {
        stop();
        won = true;
        List<String> l = records();
        best = l.isEmpty() || elapsed < time(l.get(0));
        String name = images.isEmpty() ? "Ảnh mẫu" : images.get(index).getName().replace('|', ' ').replace('\n', ' ');
        l.add(elapsed + "|" + moves + "|" + new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date()) + "|" + name);
        Collections.sort(l, new Comparator<String>() {
            public int compare(String a, String b) { return Long.valueOf(time(a)).compareTo(time(b)); }
        });
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(sb.length() > 0 ? "\n" : "").append(s);   // lưu mọi lần thắng
        getSharedPreferences("kl15", 0).edit().putString("list", sb.toString()).apply();
        wonAt = SystemClock.elapsedRealtime();
        handler.postDelayed(congrats, 4500);    // cho xem pháo hoa trước
    }

    void showWin() {
        new AlertDialog.Builder(this).setTitle(best ? "🏆 Kỷ lục mới!" : "Bạn đã thắng!")
            .setMessage("Thời gian: " + format(elapsed) + "\nSố bước: " + moves)
            .setPositiveButton("Chơi lại", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) { newGame(); }
            })
            .setNegativeButton("Xem tranh", null).show();
    }

    void showRecords() {
        List<String> l = records();
        StringBuilder sb = new StringBuilder(l.isEmpty() ? "Chưa có kỷ lục." : "");
        for (int i = 0; i < l.size(); i++) {
            String[] f = l.get(i).split("\\|", 4);
            sb.append(i + 1).append(". ").append(format(Long.parseLong(f[0]))).append(" - ").append(f[1])
              .append(" bước\n     ").append(f[2]).append(" - ").append(f[3]).append('\n');
        }
        new AlertDialog.Builder(this).setTitle("Bảng kỷ lục").setMessage(sb)
            .setPositiveButton("Đóng", null).show();
    }

    class Board extends View {
        final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        float size, left, top, downX, downY;

        Board(Context c) { super(c); }

        protected void onDraw(Canvas c) {
            if (pic == null) return;
            // Chiều cao: 2 ô phần đầu (ô lẻ + ảnh gốc) và 5 hàng mảnh ghép
            size = Math.min((getWidth() - 48f) / C, (getHeight() - 32f) / (R + 2));
            left = (getWidth() - size * C) / 2;
            top = (getHeight() - size * (R + 2)) / 2 + size * 2;
            p.setColor(0xFF444444);
            c.drawRect(left - 6, top - 6, left + size * C + 6, top + size * R + 6, p);
            c.drawRect(left - 6, top - size - 6, left + size + 6, top, p);
            p.setColor(0xFF222222);
            c.drawRect(left, top - size, left + size, top, p);
            float ph = size * 1.85f, pw = ph * C / R, px = left + size * C - pw, py = top - size * 2;
            c.drawBitmap(pic, null, new RectF(px, py, px + pw, py + ph), p);
            float gap = won ? 0 : 2;
            int w = pic.getWidth() / C;
            for (int i = 0; i <= N; i++) {
                int t = tiles[i];
                if (t == E) continue;
                Rect s = new Rect(t % C * w, t / C * w, t % C * w + w, t / C * w + w);
                float x = left + col(i) * size, y = top + row(i) * size;
                c.drawBitmap(pic, s, new RectF(x + gap, y + gap, x + size - gap, y + size - gap), p);
            }
            if (won) fireworks(c);
        }

        // Pháo hoa: nhiều chùm nổ lệch nhịp trong khoảng 6 giây
        void fireworks(Canvas c) {
            long t = SystemClock.elapsedRealtime() - wonAt;
            if (t > 6000) return;
            Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int k = 0; k < 14; k++) {
                float a = (t - k * 330) / 1400f;
                if (a < 0 || a > 1) continue;
                Random r = new Random(wonAt + k);
                float x = getWidth() * (0.15f + 0.7f * r.nextFloat()), y = getHeight() * (0.1f + 0.6f * r.nextFloat());
                int color = Color.HSVToColor(new float[]{r.nextInt(360), 0.8f, 1f});
                for (int i = 0; i < 60; i++) {
                    double g = r.nextDouble() * 2 * Math.PI;
                    float d = getWidth() * 0.35f * (0.3f + 0.7f * r.nextFloat()) * (1 - (1 - a) * (1 - a));
                    f.setColor(i % 4 == 0 ? Color.WHITE : color);
                    f.setAlpha((int) (255 * (1 - a * a)));
                    c.drawCircle(x + d * (float) Math.cos(g), y + d * (float) Math.sin(g) + a * a * size * 0.6f, size * 0.035f, f);
                }
            }
            postInvalidateDelayed(16);
        }

        // Chạm hoặc vuốt bắt đầu từ mảnh ghép đều trượt được
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { downX = e.getX(); downY = e.getY(); }
            else if (e.getAction() == MotionEvent.ACTION_UP) {
                int x = (int) Math.floor((downX - left) / size), y = (int) Math.floor((downY - top) / size);
                if (x >= 0 && x < C && y >= 0 && y < R) tap(y * C + x);
                else if (x == 0 && y == -1) tap(E);
            }
            return true;
        }
    }
}

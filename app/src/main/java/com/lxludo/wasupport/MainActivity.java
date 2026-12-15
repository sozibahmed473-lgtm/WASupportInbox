package com.lxludo.wasupport;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String PREFS = "WASupportPrefs";
    private static final String APP_SECRET = "wa_app_998877";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LinearLayout rootLayout, listContainer, chatMessagesContainer, chatScreen, listScreen;
    private ScrollView chatScroll;
    private TextView tvChatHeaderTitle, tvStatusIndicator;
    private EditText etReplyInput;

    private String activePhone = null;
    private List<ChatMessage> allMessages = new ArrayList<>();
    private int lastMessageCount = -1;
    private float d;

    private static class ChatMessage {
        String time, phone, name, dir, text;
    }

    private final Runnable autoRefreshRunnable = new Runnable() {
        @Override
        public void run() {
            fetchMessagesFromServer(true);
            mainHandler.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(Color.parseColor("#0B141A"));

        buildChatListScreen();
        buildChatDetailScreen();

        rootLayout.addView(listScreen);
        rootLayout.addView(chatScreen);
        setContentView(rootLayout);

        if (getScriptUrl().isEmpty()) {
            openSettingsDialog();
        } else {
            fetchMessagesFromServer(false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mainHandler.post(autoRefreshRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(autoRefreshRunnable);
    }

    private void buildChatListScreen() {
        listScreen = new LinearLayout(this);
        listScreen.setOrientation(LinearLayout.VERTICAL);
        listScreen.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(Color.parseColor("#1F2C34"));
        topBar.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView title = new TextView(this);
        title.setText("💬 WA Support Inbox");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(null, Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        topBar.addView(title);

        tvStatusIndicator = new TextView(this);
        tvStatusIndicator.setText("●");
        tvStatusIndicator.setTextColor(Color.parseColor("#25D366"));
        tvStatusIndicator.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvStatusIndicator.setPadding(0, 0, dp(14), 0);
        topBar.addView(tvStatusIndicator);

        TextView btnRefresh = new TextView(this);
        btnRefresh.setText("↻");
        btnRefresh.setTextColor(Color.WHITE);
        btnRefresh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        btnRefresh.setPadding(dp(8), 0, dp(12), 0);
        btnRefresh.setOnClickListener(v -> fetchMessagesFromServer(false));
        topBar.addView(btnRefresh);

        TextView btnSettings = new TextView(this);
        btnSettings.setText("⚙️");
        btnSettings.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        btnSettings.setOnClickListener(v -> openSettingsDialog());
        topBar.addView(btnSettings);

        listScreen.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        listScreen.addView(scroll);
    }

    private void buildChatDetailScreen() {
        chatScreen = new LinearLayout(this);
        chatScreen.setOrientation(LinearLayout.VERTICAL);
        chatScreen.setVisibility(View.GONE);
        chatScreen.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(Color.parseColor("#1F2C34"));
        header.setPadding(dp(12), dp(12), dp(12), dp(12));

        TextView btnBack = new TextView(this);
        btnBack.setText("←");
        btnBack.setTextColor(Color.WHITE);
        btnBack.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        btnBack.setPadding(dp(4), 0, dp(14), 0);
        btnBack.setOnClickListener(v -> closeChatDetail());
        header.addView(btnBack);

        tvChatHeaderTitle = new TextView(this);
        tvChatHeaderTitle.setTextColor(Color.WHITE);
        tvChatHeaderTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvChatHeaderTitle.setTypeface(null, Typeface.BOLD);
        tvChatHeaderTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(tvChatHeaderTitle);

        chatScreen.addView(header);

        chatScroll = new ScrollView(this);
        chatScroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));
        chatMessagesContainer = new LinearLayout(this);
        chatMessagesContainer.setOrientation(LinearLayout.VERTICAL);
        chatMessagesContainer.setPadding(dp(12), dp(12), dp(12), dp(12));
        chatScroll.addView(chatMessagesContainer);
        chatScreen.addView(chatScroll);

        LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(Color.parseColor("#1F2C34"));
        bottomBar.setPadding(dp(8), dp(8), dp(8), dp(8));

        etReplyInput = new EditText(this);
        etReplyInput.setHint("উত্তর লিখুন...");
        etReplyInput.setTextColor(Color.WHITE);
        etReplyInput.setHintTextColor(Color.parseColor("#8696A0"));
        etReplyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        etReplyInput.setMaxLines(4);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.parseColor("#2A3942"));
        inputBg.setCornerRadius(dp(22));
        etReplyInput.setBackground(inputBg);
        etReplyInput.setPadding(dp(16), dp(10), dp(16), dp(10));
        etReplyInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        bottomBar.addView(etReplyInput);

        TextView btnSend = new TextView(this);
        btnSend.setText("➤");
        btnSend.setTextColor(Color.WHITE);
        btnSend.setGravity(Gravity.CENTER);
        btnSend.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        GradientDrawable sendBg = new GradientDrawable();
        sendBg.setColor(Color.parseColor("#00A884"));
        sendBg.setShape(GradientDrawable.OVAL);
        btnSend.setBackground(sendBg);
        LinearLayout.LayoutParams sParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        sParams.setMargins(dp(8), 0, 0, 0);
        btnSend.setLayoutParams(sParams);
        btnSend.setOnClickListener(v -> sendReplyToClient());
        bottomBar.addView(btnSend);

        chatScreen.addView(bottomBar);
    }

    private void openChatDetail(String phone, String name) {
        activePhone = phone;
        tvChatHeaderTitle.setText(name + "\n+" + phone);
        listScreen.setVisibility(View.GONE);
        chatScreen.setVisibility(View.VISIBLE);
        renderActiveChatMessages();
    }

    private void closeChatDetail() {
        activePhone = null;
        chatScreen.setVisibility(View.GONE);
        listScreen.setVisibility(View.VISIBLE);
        renderChatList();
    }

    @Override
    public void onBackPressed() {
        if (activePhone != null) {
            closeChatDetail();
        } else {
            super.onBackPressed();
        }
    }

    private void renderChatList() {
        listContainer.removeAllViews();
        Map<String, ChatMessage> latestByPhone = new LinkedHashMap<>();
        for (int i = allMessages.size() - 1; i >= 0; i--) {
            ChatMessage m = allMessages.get(i);
            if (!latestByPhone.containsKey(m.phone)) {
                latestByPhone.put(m.phone, m);
            }
        }

        if (latestByPhone.isEmpty()) {
            TextView tvEmpty = new TextView(this);
            tvEmpty.setText("এখনো কোনো ক্লায়েন্ট মেসেজ পাঠায়নি।\nউপরের ⚙️ আইকনে API সেটআপ চেক করুন।");
            tvEmpty.setTextColor(Color.parseColor("#8696A0"));
            tvEmpty.setGravity(Gravity.CENTER);
            tvEmpty.setPadding(dp(20), dp(60), dp(20), dp(20));
            listContainer.addView(tvEmpty);
            return;
        }

        for (ChatMessage m : latestByPhone.values()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(16), dp(14), dp(16), dp(14));
            row.setOnClickListener(v -> openChatDetail(m.phone, m.name));

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);

            TextView tvName = new TextView(this);
            tvName.setText(m.name + " (+" + m.phone + ")");
            tvName.setTextColor(Color.WHITE);
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvName.setTypeface(null, Typeface.BOLD);
            tvName.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
            top.addView(tvName);

            TextView tvTime = new TextView(this);
            tvTime.setText(m.time);
            tvTime.setTextColor(Color.parseColor("#8696A0"));
            tvTime.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            top.addView(tvTime);
            row.addView(top);

            TextView tvSub = new TextView(this);
            tvSub.setText((m.dir.equals("out") ? "আপনি: " : "") + m.text);
            tvSub.setTextColor(Color.parseColor("#8696A0"));
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tvSub.setMaxLines(1);
            tvSub.setPadding(0, dp(4), 0, 0);
            row.addView(tvSub);

            View divider = new View(this);
            divider.setBackgroundColor(Color.parseColor("#1F2C34"));
            divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

            listContainer.addView(row);
            listContainer.addView(divider);
        }
    }

    private void renderActiveChatMessages() {
        if (activePhone == null) return;
        chatMessagesContainer.removeAllViews();

        for (ChatMessage m : allMessages) {
            if (!m.phone.equals(activePhone)) continue;
            boolean isOut = "out".equals(m.dir);

            LinearLayout wrapper = new LinearLayout(this);
            wrapper.setOrientation(LinearLayout.VERTICAL);
            wrapper.setGravity(isOut ? Gravity.END : Gravity.START);
            LinearLayout.LayoutParams wParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wParams.setMargins(0, dp(4), 0, dp(4));
            wrapper.setLayoutParams(wParams);

            LinearLayout bubble = new LinearLayout(this);
            bubble.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor(isOut ? "#005C4B" : "#202C33"));
            bg.setCornerRadius(dp(12));
            bubble.setBackground(bg);
            bubble.setPadding(dp(12), dp(8), dp(12), dp(6));

            bubble.setOnClickListener(v -> {
                ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cb != null) {
                    cb.setPrimaryClip(ClipData.newPlainText("ClientMsg", m.text));
                    Toast.makeText(this, "মেসেজ কপি হয়েছে ✓ (🤖 চাপুন)", Toast.LENGTH_SHORT).show();
                }
            });

            TextView tvMsg = new TextView(this);
            tvMsg.setText(m.text);
            tvMsg.setTextColor(Color.WHITE);
            tvMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            tvMsg.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.75));
            bubble.addView(tvMsg);

            TextView tvT = new TextView(this);
            tvT.setText(m.time);
            tvT.setTextColor(Color.parseColor("#8696A0"));
            tvT.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            tvT.setGravity(Gravity.END);
            bubble.addView(tvT);

            wrapper.addView(bubble);
            chatMessagesContainer.addView(wrapper);
        }

        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void fetchMessagesFromServer(boolean silent) {
        String scriptUrl = getScriptUrl();
        if (scriptUrl.isEmpty()) return;

        executor.execute(() -> {
            try {
                String fullUrl = scriptUrl + (scriptUrl.contains("?") ? "&" : "?")
                        + "secret=" + APP_SECRET + "&action=fetch";
                HttpURLConnection conn = (HttpURLConnection) new URL(fullUrl).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(12000);

                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();

                    JSONObject json = new JSONObject(sb.toString());
                    if (json.optBoolean("status")) {
                        JSONArray arr = json.getJSONArray("messages");
                        List<ChatMessage> loaded = new ArrayList<>();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.getJSONObject(i);
                            ChatMessage cm = new ChatMessage();
                            cm.time = o.optString("time");
                            cm.phone = o.optString("phone");
                            cm.name = o.optString("name");
                            cm.dir = o.optString("dir");
                            cm.text = o.optString("text");
                            loaded.add(cm);
                        }
                        mainHandler.post(() -> {
                            tvStatusIndicator.setTextColor(Color.parseColor("#25D366"));
                            if (loaded.size() != lastMessageCount) {
                                lastMessageCount = loaded.size();
                                allMessages = loaded;
                                if (activePhone != null) renderActiveChatMessages();
                                else renderChatList();
                            }
                        });
                    }
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    tvStatusIndicator.setTextColor(Color.parseColor("#EF4444"));
                    if (!silent) Toast.makeText(this, "সার্ভার কানেক্ট হয়নি", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void sendReplyToClient() {
        String text = etReplyInput.getText().toString().trim();
        if (text.isEmpty() || activePhone == null) return;

        String phoneId = getPhoneNumberId();
        String token = getAccessToken();
        if (phoneId.isEmpty() || token.isEmpty()) {
            Toast.makeText(this, "আগে ⚙️ থেকে Meta API তথ্য সেভ করুন!", Toast.LENGTH_SHORT).show();
            openSettingsDialog();
            return;
        }

        final String targetPhone = activePhone;
        etReplyInput.setText("");

        ChatMessage localMsg = new ChatMessage();
        localMsg.time = "এখন";
        localMsg.phone = targetPhone;
        localMsg.name = "Support";
        localMsg.dir = "out";
        localMsg.text = text;
        allMessages.add(localMsg);
        renderActiveChatMessages();

        executor.execute(() -> {
            try {
                URL url = new URL("https://graph.facebook.com/v21.0/" + phoneId + "/messages");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Authorization", "Bearer " + token);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);

                JSONObject textObj = new JSONObject();
                textObj.put("body", text);
                JSONObject payload = new JSONObject();
                payload.put("messaging_product", "whatsapp");
                payload.put("to", targetPhone);
                payload.put("type", "text");
                payload.put("text", textObj);

                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }

                int code = conn.getResponseCode();
                if (code == 200) {
                    saveOutgoingToScript(targetPhone, text);
                } else {
                    mainHandler.post(() -> Toast.makeText(this, "মেসেজ যায়নি! Error: " + code, Toast.LENGTH_LONG).show());
                }
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(this, "নেটওয়ার্ক সমস্যা!", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void saveOutgoingToScript(String phone, String text) {
        String scriptUrl = getScriptUrl();
        if (scriptUrl.isEmpty()) return;
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(scriptUrl).openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            JSONObject body = new JSONObject();
            body.put("secret", APP_SECRET);
            body.put("action", "save_out");
            body.put("phone", phone);
            body.put("text", text);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            conn.getResponseCode();
        } catch (Exception ignored) {}
    }

    private void openSettingsDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(18), dp(12), dp(18), dp(12));

        EditText etUrl = new EditText(this);
        etUrl.setHint("Google Apps Script Web App URL");
        etUrl.setText(getScriptUrl());
        layout.addView(etUrl);

        EditText etPhoneId = new EditText(this);
        etPhoneId.setHint("Meta Phone Number ID");
        etPhoneId.setText(getPhoneNumberId());
        etPhoneId.setInputType(InputType.TYPE_CLASS_NUMBER);
        layout.addView(etPhoneId);

        EditText etToken = new EditText(this);
        etToken.setHint("Meta Permanent Access Token");
        etToken.setText(getAccessToken());
        layout.addView(etToken);

        new AlertDialog.Builder(this)
                .setTitle("⚙️ WhatsApp API সেটআপ")
                .setView(layout)
                .setPositiveButton("সেভ করুন", (d, w) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putString("script_url", etUrl.getText().toString().trim())
                            .putString("phone_id", etPhoneId.getText().toString().trim())
                            .putString("access_token", etToken.getText().toString().trim())
                            .apply();
                    Toast.makeText(this, "সেভ হয়েছে ✓", Toast.LENGTH_SHORT).show();
                    fetchMessagesFromServer(false);
                })
                .setNegativeButton("বাতিল", null)
                .show();
    }

    private String getScriptUrl() { return getSharedPreferences(PREFS, MODE_PRIVATE).getString("script_url", ""); }
    private String getPhoneNumberId() { return getSharedPreferences(PREFS, MODE_PRIVATE).getString("phone_id", ""); }
    private String getAccessToken() { return getSharedPreferences(PREFS, MODE_PRIVATE).getString("access_token", ""); }
    private int dp(int v) { return (int) (v * d); }
}

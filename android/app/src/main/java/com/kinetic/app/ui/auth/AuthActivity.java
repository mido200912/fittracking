package com.kinetic.app.ui.auth;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kinetic.app.BuildConfig;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.prefs.TokenStore;
import com.kinetic.app.data.remote.ApiClient;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AuthActivity extends AppCompatActivity {
    private boolean registerMode = false;
    private TokenStore tokenStore;
    private GoogleSignInClient googleClient;

    private View tilName, cardSignedIn, layoutForms;
    private EditText etName, etEmail, etPass;
    private TextView tabLogin, tabRegister, tvStatus, tvSignedInEmail;
    private MaterialButton btnSubmit;
    private ProgressBar pbLoading;

    private final ActivityResultLauncher<Intent> googleLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
                    setLoading(false);
                    tvStatus.setText("تم إلغاء تسجيل الدخول بحساب Google.");
                    return;
                }
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    String idToken = account != null ? account.getIdToken() : null;
                    if (idToken == null || idToken.isEmpty()) {
                        setLoading(false);
                        tvStatus.setText("تعذر استلام رمز Google — تأكد من إعداد SHA-1 في Google Cloud أو سجّل بالإيميل.");
                        return;
                    }
                    exchangeGoogleIdToken(idToken, account.getEmail());
                } catch (ApiException e) {
                    setLoading(false);
                    if (e.getStatusCode() == 10) {
                        tvStatus.setText("يلزم ربط بصمة التطبيق (SHA-1) في Google Cloud لتفعيل دخول Google — يمكنك التسجيل بالإيميل الآن مباشرة.");
                    } else {
                        tvStatus.setText("تعذر تسجيل الدخول بـ Google (كود " + e.getStatusCode() + ") — جرب التسجيل بالإيميل.");
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_auth);

        tokenStore = new TokenStore(this);

        View btnBack = findViewById(R.id.btn_back_auth);
        View btnGoogle = findViewById(R.id.btn_auth_google);
        View btnLogout = findViewById(R.id.btn_auth_logout);
        View tvOtpTrigger = findViewById(R.id.tv_auth_otp_trigger);
        tabLogin = findViewById(R.id.tab_mode_login);
        tabRegister = findViewById(R.id.tab_mode_register);
        tilName = findViewById(R.id.til_auth_name);
        etName = findViewById(R.id.et_auth_name);
        etEmail = findViewById(R.id.et_auth_email);
        etPass = findViewById(R.id.et_auth_password);
        btnSubmit = findViewById(R.id.btn_auth_submit);
        tvStatus = findViewById(R.id.tv_auth_status);
        pbLoading = findViewById(R.id.pb_auth_loading);
        cardSignedIn = findViewById(R.id.card_signed_in_state);
        layoutForms = findViewById(R.id.layout_auth_forms);
        tvSignedInEmail = findViewById(R.id.tv_signed_in_email);

        for (View v : new View[]{btnBack, btnGoogle, btnSubmit, btnLogout}) {
            TactileTouchListener.attach(v);
        }

        btnBack.setOnClickListener(v -> finish());

        // Setup Google Sign-In client with Web Client ID from BuildConfig
        if (BuildConfig.GOOGLE_WEB_CLIENT_ID != null && !BuildConfig.GOOGLE_WEB_CLIENT_ID.isEmpty()) {
            GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestIdToken(BuildConfig.GOOGLE_WEB_CLIENT_ID)
                    .requestEmail()
                    .build();
            googleClient = GoogleSignIn.getClient(this, gso);
        }

        btnGoogle.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            if (googleClient == null) {
                tvStatus.setText("تسجيل Google غير مهيّأ بعد — استخدم التسجيل بالبريد الإلكتروني.");
                return;
            }
            setLoading(true);
            tvStatus.setText("جاري فتح حسابات Google...");
            googleClient.signOut().addOnCompleteListener(t -> googleLauncher.launch(googleClient.getSignInIntent()));
        });

        tabLogin.setOnClickListener(v -> setMode(false));
        tabRegister.setOnClickListener(v -> setMode(true));

        btnSubmit.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            if (registerMode) performRegister();
            else performLogin();
        });

        tvOtpTrigger.setOnClickListener(v -> showOtpDialog());

        btnLogout.setOnClickListener(v -> {
            tokenStore.clear();
            if (googleClient != null) googleClient.signOut();
            refreshSignedInUi();
            Toast.makeText(this, "تم تسجيل الخروج", Toast.LENGTH_SHORT).show();
        });

        setMode(false);
        refreshSignedInUi();
    }

    private void refreshSignedInUi() {
        if (tokenStore.isSignedIn()) {
            cardSignedIn.setVisibility(View.VISIBLE);
            layoutForms.setVisibility(View.GONE);
            tvSignedInEmail.setText(tokenStore.getEmail());
        } else {
            cardSignedIn.setVisibility(View.GONE);
            layoutForms.setVisibility(View.VISIBLE);
        }
    }

    private void setMode(boolean register) {
        this.registerMode = register;
        tilName.setVisibility(register ? View.VISIBLE : View.GONE);
        btnSubmit.setText(register ? "إنشاء الحساب الآن" : "تسجيل الدخول");
        tabLogin.setBackgroundResource(!register ? R.drawable.bg_pill_signal : 0);
        tabLogin.setTextColor(getColor(!register ? R.color.kinetic_signal : R.color.kinetic_muted));
        tabRegister.setBackgroundResource(register ? R.drawable.bg_pill_signal : 0);
        tabRegister.setTextColor(getColor(register ? R.color.kinetic_signal : R.color.kinetic_muted));
        tvStatus.setText("");
    }

    private void performLogin() {
        String email = etEmail.getText().toString().trim();
        String pass = etPass.getText().toString();
        if (!email.contains("@") || pass.isEmpty()) {
            tvStatus.setText("أدخل البريد الإلكتروني وكلمة المرور بشكل صحيح.");
            return;
        }
        setLoading(true);
        tvStatus.setText("جاري تسجيل الدخول...");
        JsonObject body = new JsonObject();
        body.addProperty("email", email);
        body.addProperty("password", pass);

        ApiClient.getService(this).login(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                setLoading(false);
                if (res.isSuccessful() && res.body() != null) {
                    saveAndFinish(res.body(), email, "تم تسجيل الدخول بنجاح ✓");
                } else {
                    tvStatus.setText(parseErrorMessage(res, "البريد الإلكتروني أو كلمة المرور غير صحيحة."));
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                setLoading(false);
                tvStatus.setText("تحقق من الاتصال بالإنترنت وحاول مرة أخرى.");
            }
        });
    }

    private void performRegister() {
        String name = etName.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String pass = etPass.getText().toString();
        if (name.isEmpty()) {
            tvStatus.setText("أدخل اسمك أولاً.");
            return;
        }
        if (!email.contains("@")) {
            tvStatus.setText("أدخل بريد إلكتروني صحيح.");
            return;
        }
        if (pass.length() < 8) {
            tvStatus.setText("كلمة المرور يجب أن تكون 8 أحرف أو أرقام على الأقل.");
            return;
        }

        setLoading(true);
        tvStatus.setText("جاري إنشاء حسابك...");
        JsonObject body = new JsonObject();
        body.addProperty("name", name);
        body.addProperty("email", email);
        body.addProperty("password", pass);

        ApiClient.getService(this).register(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                setLoading(false);
                if (res.isSuccessful() && res.body() != null) {
                    boolean verified = res.body().has("user")
                            && res.body().getAsJsonObject("user").has("isVerified")
                            && res.body().getAsJsonObject("user").get("isVerified").getAsBoolean();
                    if (verified) {
                        saveAndFinish(res.body(), email, "تم إنشاء حسابك وتفعيله بنجاح ✓");
                    } else {
                        tokenStore.saveSession(
                                res.body().get("accessToken").getAsString(),
                                res.body().get("refreshToken").getAsString(),
                                email,
                                false
                        );
                        tvStatus.setText("تم إرسال كود تفعيل من 6 أرقام إلى بريدك الإلكتروني.");
                        showOtpDialog();
                    }
                } else {
                    tvStatus.setText(parseErrorMessage(res, "تعذر إنشاء الحساب — تأكد من البريد الإلكتروني."));
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                setLoading(false);
                tvStatus.setText("تحقق من الاتصال بالإنترنت وحاول مرة أخرى.");
            }
        });
    }

    private void exchangeGoogleIdToken(String idToken, String emailHint) {
        tvStatus.setText("جاري ربط حساب Google...");
        JsonObject body = new JsonObject();
        body.addProperty("idToken", idToken);
        ApiClient.getService(this).googleSignIn(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                setLoading(false);
                if (res.isSuccessful() && res.body() != null) {
                    String em = emailHint;
                    if (res.body().has("user") && res.body().getAsJsonObject("user").has("email")) {
                        em = res.body().getAsJsonObject("user").get("email").getAsString();
                    }
                    saveAndFinish(res.body(), em != null ? em : "Google Account", "تم الدخول بحساب Google بنجاح ✓");
                } else {
                    tvStatus.setText(parseErrorMessage(res, "تعذر التحقق من حساب Google على السيرفر."));
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                setLoading(false);
                tvStatus.setText("تحقق من الاتصال بالإنترنت.");
            }
        });
    }

    private void showOtpDialog() {
        EditText etOtp = new EditText(this);
        etOtp.setHint("أدخل الكود المكون من 6 أرقام");
        etOtp.setPadding(48, 32, 48, 24);
        new AlertDialog.Builder(this)
                .setTitle("تفعيل البريد الإلكتروني")
                .setView(etOtp)
                .setPositiveButton("تفعيل", (d, w) -> {
                    String code = etOtp.getText().toString().trim();
                    String email = etEmail.getText().toString().trim();
                    if (email.isEmpty()) email = tokenStore.getEmail() != null ? tokenStore.getEmail() : "";
                    if (code.length() != 6 || email.isEmpty()) {
                        tvStatus.setText("أدخل البريد الإلكتروني وكود التفعيل (6 أرقام).");
                        return;
                    }
                    setLoading(true);
                    JsonObject body = new JsonObject();
                    body.addProperty("email", email);
                    body.addProperty("code", code);
                    String finalEmail = email;
                    ApiClient.getService(this).verifyOtp(body).enqueue(new Callback<JsonObject>() {
                        @Override
                        public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                            setLoading(false);
                            if (res.isSuccessful() && res.body() != null) {
                                saveAndFinish(res.body(), finalEmail, "تم تفعيل حسابك بالكامل ✓");
                            } else {
                                tvStatus.setText("الكود غير صحيح أو منتهي الصلاحية.");
                            }
                        }

                        @Override
                        public void onFailure(Call<JsonObject> call, Throwable t) {
                            setLoading(false);
                            tvStatus.setText("تحقق من الاتصال بالإنترنت.");
                        }
                    });
                })
                .setNegativeButton("إغلاق", null)
                .show();
    }

    private void saveAndFinish(JsonObject body, String email, String toastMsg) {
        tokenStore.saveSession(
                body.get("accessToken").getAsString(),
                body.get("refreshToken").getAsString(),
                email,
                false
        );
        AppDatabase.IO.execute(() -> {
            UserProfileEntity profile = AppDatabase.getInstance(this).kineticDao().getProfile();
            if (profile != null) {
                ApiClient.syncProfileToCloud(this, profile);
            }
        });
        Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
        finish();
    }

    private String parseErrorMessage(Response<JsonObject> res, String fallback) {
        try {
            if (res.errorBody() != null) {
                String raw = res.errorBody().string();
                JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                if (obj.has("error") && obj.get("error").isJsonObject()) {
                    JsonObject err = obj.getAsJsonObject("error");
                    String code = err.has("code") ? err.get("code").getAsString() : "";
                    if ("EMAIL_EXISTS".equals(code)) return "هذا البريد الإلكتروني مسجّل بالفعل — جرّب تسجيل الدخول.";
                    if ("INVALID_CREDENTIALS".equals(code)) return "البريد الإلكتروني أو كلمة المرور غير صحيحة.";
                    if ("DEVICE_SIGNUP_LIMIT".equals(code)) return "وصلت للحد الأقصى للتسجيل اليومي من هذا الجهاز.";
                    if ("VALIDATION_ERROR".equals(code)) return "تأكد من صحة البريد الإلكتروني وكلمة المرور (8 أحرف+).";
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }

    private void setLoading(boolean loading) {
        pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSubmit.setEnabled(!loading);
    }
}

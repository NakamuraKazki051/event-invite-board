import { useState, type FormEvent } from "react";
import { Link, Navigate, useSearchParams } from "react-router";
import { api, ApiError, errorMessage } from "../api";
import { useAuth } from "../auth";
import { DISPLAY_NAME_MAX, displayNameLength, safeNext } from "../text";

type Mode = "login" | "register";

/** 画面でも同じ決まりを確かめて、送る前に分かるエラーはすぐ出す(サーバーでも必ず確かめる) */
function validate(mode: Mode, form: Record<"email" | "password" | "displayName", string>): string | null {
  if (mode === "register") {
    if (!form.displayName.trim()) return "表示名を入力してください";
    if (displayNameLength(form.displayName.trim()) > DISPLAY_NAME_MAX) return "表示名は50文字以内で入力してください";
  }
  if (!form.email.trim()) return "メールアドレスを入力してください";
  if (!form.password) return "パスワードを入力してください";
  if (mode === "register" && (form.password.length < 8 || form.password.length > 72)) {
    return "パスワードは8〜72文字で入力してください";
  }
  return null;
}

/** ログイン(/login)と新規登録(/register)。?next= があれば、ログインのあとその画面へ戻る */
export function LoginPage({ mode }: { mode: Mode }) {
  const { me, login, register, sessionExpired } = useAuth();
  const [params] = useSearchParams();
  const [form, setForm] = useState({ email: "", password: "", displayName: "" });
  const [error, setError] = useState<string | null>(null);
  const [sending, setSending] = useState(false);
  // メールアドレスの確認待ちのアドレス。あれば、フォームの代わりに案内を出す
  const [unverifiedEmail, setUnverifiedEmail] = useState<string | null>(null);

  // 2段階認証。パスワードが合って、認証アプリのコードが要るとき
  const [needsCode, setNeedsCode] = useState(false);
  const [code, setCode] = useState("");

  // ログイン済みなら(ログイン直後も)元の画面へ
  if (me) return <Navigate to={safeNext(params.get("next"))} replace />;

  const next = params.get("next");
  const query = next ? `?next=${encodeURIComponent(next)}` : "";
  const set = (name: keyof typeof form) => (e: { target: { value: string } }) =>
    setForm({ ...form, [name]: e.target.value });

  async function submit(event: FormEvent) {
    event.preventDefault();
    const invalid = needsCode && !code.trim() ? "認証コードを入力してください" : validate(mode, form);
    if (invalid) {
      setError(invalid);
      return;
    }
    const email = form.email.trim();
    setSending(true);
    setError(null);
    try {
      if (mode === "login") {
        await login(email, form.password, needsCode ? code.trim() : undefined);
      } else {
        await register({ email, password: form.password, displayName: form.displayName.trim() });
      }
    } catch (e) {
      // 登録の直後も、続けて行うログインがここに来る
      if (e instanceof ApiError && e.code === "TWO_FACTOR_REQUIRED") {
        setNeedsCode(true);
      } else if (e instanceof ApiError && e.status === 403) {
        setUnverifiedEmail(email);
      } else {
        setError(errorMessage(e));
      }
      setSending(false);
    }
  }

  if (unverifiedEmail) {
    return <UnverifiedNotice email={unverifiedEmail} loginPath={`/login${query}`} onBack={() => setUnverifiedEmail(null)} />;
  }

  if (needsCode) {
    return (
      <div className="narrow">
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <form className="sheet form" onSubmit={submit} noValidate>
          <h1>2段階認証</h1>
          <p>認証アプリに出ている6桁のコードを入力してください。スマホが手元にないときは、リカバリーコードも使えます。</p>
          <label>
            認証コード
            <input
              name="code"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              inputMode="numeric"
              autoComplete="one-time-code"
              maxLength={20}
              autoFocus
            />
          </label>
          <button type="submit" className="button primary" disabled={sending}>
            {sending ? "確認中…" : "ログインする"}
          </button>
          <button
            type="button"
            className="text-button"
            onClick={() => {
              setNeedsCode(false);
              setCode("");
              setError(null);
            }}
          >
            ログイン画面に戻る
          </button>
        </form>
      </div>
    );
  }

  return (
    <div className="narrow">
      <h1>{mode === "login" ? "ログイン" : "新規登録"}</h1>
      <nav className="tabs" aria-label="ログインと登録">
        <Link to={`/login${query}`} aria-current={mode === "login" ? "page" : undefined}>
          ログイン
        </Link>
        <Link to={`/register${query}`} aria-current={mode === "register" ? "page" : undefined}>
          新規登録
        </Link>
      </nav>
      {sessionExpired && !error && (
        <p className="notice-line">ログインの有効期限が切れました。もう一度ログインしてください</p>
      )}
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <form className="sheet form" onSubmit={submit} noValidate>
        {mode === "register" && (
          <label>
            表示名
            <input name="displayName" value={form.displayName} onChange={set("displayName")} autoComplete="nickname" />
            <small>主催者名やコメントに表示します。50字まで</small>
          </label>
        )}
        <label>
          メールアドレス
          <input name="email" type="email" value={form.email} onChange={set("email")} autoComplete="email" />
        </label>
        <label>
          パスワード
          <input
            name="password"
            type="password"
            value={form.password}
            onChange={set("password")}
            autoComplete={mode === "login" ? "current-password" : "new-password"}
          />
          {mode === "register" && <small>8〜72文字。登録すると、確認のメールを送ります</small>}
        </label>
        <button type="submit" className="button primary" disabled={sending}>
          {sending ? "送信中…" : mode === "login" ? "ログインする" : "登録する"}
        </button>
        {mode === "login" && <Link to="/forgot-password">パスワードを忘れた方</Link>}
      </form>
    </div>
  );
}

/** メールアドレスの確認が済んでいない人への案内 */
function UnverifiedNotice({ email, loginPath, onBack }: { email: string; loginPath: string; onBack: () => void }) {
  const [sending, setSending] = useState(false);
  const [resent, setResent] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function resend() {
    setSending(true);
    setError(null);
    setResent(false);
    try {
      await api<void>("/api/auth/resend-verification", { method: "POST", body: { email } });
      setResent(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSending(false);
    }
  }

  return (
    <div className="narrow">
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <div className="sheet form">
        <h1>メールを確認してください</h1>
        <p>{email} に届いたメールのリンクを開くと、ログインできるようになります。リンクの有効期限は24時間です。</p>
        <p>数分待っても届かないときは、迷惑メールのフォルダを確認するか、下のボタンで送り直してください。</p>
        {resent && <p className="notice-line">確認メールを送り直しました</p>}
        <button type="button" className="button" disabled={sending} onClick={resend}>
          {sending ? "送信中…" : "確認メールを送り直す"}
        </button>
        <Link to={loginPath} onClick={onBack}>
          ログイン画面に戻る
        </Link>
      </div>
    </div>
  );
}

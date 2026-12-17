// このファイルは自動で作っている。直接書き換えない。
// API を変えたら backend で mvn test -Dtest=OpenApiDocTest -Dopenapi.update=true を実行すると、
// docs/openapi.yaml と一緒に作り直される(OpenApiDocTest が、コードと合っているかも確かめる)

export interface ApiError {
  /** 画面が出し分けに使う目印。ログインで認証アプリのコードが要るときの TWO_FACTOR_REQUIRED だけ。ほかは付かない */
  code?: string;
  /** 画面にそのまま出せる日本語の説明 */
  message: string;
  /** HTTP ステータス */
  status: number;
  timestamp: string;
}

export interface CodeRequest {
  code: string;
}

export interface CommentPage {
  /** 新しい順 */
  comments: CommentResponse[];
  /** もっと前のコメントを読むときに cursor に渡す値。無ければ null */
  nextCursor: string | null;
}

export interface CommentRequest {
  body: string;
  inviteCode?: string;
}

export interface CommentResponse {
  body: string;
  /** イベントの主催者のコメントか */
  byHost: boolean;
  createdAt: string;
  id: string;
  /** 自分のコメントか */
  mine: boolean;
  user: PublicUser;
}

export interface DeleteAccountRequest {
  password: string;
}

export interface DisableRequest {
  code: string;
  password: string;
}

export interface EventPage {
  events: EventSummary[];
  /** 次のページを読むときに cursor に渡す値。続きが無ければ null */
  nextCursor: string | null;
  /** 条件に合うイベントの全部の数 */
  total: number;
}

export interface EventRequest {
  /** 定員。決めないなら省く */
  capacity?: number;
  category: "MUSIC" | "SPORTS" | "STUDY" | "LOCAL" | "OTHER";
  description: string;
  endsAt: string;
  /** true なら、招待リンクを開いた人だけに見せる */
  inviteOnly: boolean;
  /** true ならオンライン(onlineUrl が要る)、false なら会場(prefecture と place が要る) */
  online: boolean;
  onlineUrl?: string;
  place?: string;
  prefecture?: string;
  startsAt: string;
  title: string;
}

export interface EventResponse {
  /** 「気になる」に入れているか */
  bookmarked: boolean;
  cancelled: boolean;
  /** 定員。決めていなければ null */
  capacity: number | null;
  category: "MUSIC" | "SPORTS" | "STUDY" | "LOCAL" | "OTHER";
  description: string;
  endsAt: string;
  /** 管理者が非表示にしているか。主催者と管理者だけが見られる */
  hidden: boolean;
  host: PublicUser;
  /** 自分が主催しているか */
  hosting: boolean;
  id: string;
  /** 画像の URL。無ければ null */
  imageUrl: string | null;
  /** 招待リンク(/invite/コード)のコード。主催者以外には null */
  inviteCode: string | null;
  inviteOnly: boolean;
  /** 自分が参加しているか */
  joined: boolean;
  online: boolean;
  /** オンラインの参加URL。主催者と参加している人以外には null */
  onlineUrl: string | null;
  /** 参加人数。主催者は数えない */
  participantCount: number;
  place: string | null;
  prefecture: string | null;
  startsAt: string;
  title: string;
  /** 自分がキャンセル待ちをしているか */
  waiting: boolean;
  /** キャンセル待ちの人数 */
  waitlistCount: number;
  /** 自分のキャンセル待ちの順番(1から)。待っていなければ null */
  waitlistPosition: number | null;
}

export interface EventSummary {
  /** 「気になる」に入れているか */
  bookmarked: boolean;
  cancelled: boolean;
  /** 定員。決めていなければ null */
  capacity: number | null;
  category: "MUSIC" | "SPORTS" | "STUDY" | "LOCAL" | "OTHER";
  endsAt: string;
  /** 自分が主催しているか */
  hosting: boolean;
  id: string;
  /** 画像の URL。無ければ null */
  imageUrl: string | null;
  inviteOnly: boolean;
  /** 自分が参加しているか */
  joined: boolean;
  online: boolean;
  /** 参加人数。主催者は数えない */
  participantCount: number;
  place: string | null;
  prefecture: string | null;
  startsAt: string;
  title: string;
  /** 自分がキャンセル待ちをしているか */
  waiting: boolean;
}

export interface ForgotPasswordRequest {
  email: string;
}

export interface JoinRequest {
  inviteCode?: string;
}

export interface LoginRequest {
  code?: string;
  email: string;
  password: string;
}

export interface MarkReadRequest {
  upTo?: number;
}

export interface NotificationPage {
  /** 続きを読むときに cursor に渡す値。無ければ null */
  nextCursor: string | null;
  /** 新しい順 */
  notifications: NotificationResponse[];
}

export interface NotificationResponse {
  /** 参加・コメントをした人の表示名。ほかの通知では null */
  actorName: string | null;
  createdAt: string;
  eventId: string;
  eventTitle: string;
  id: string;
  kind: "PROMOTED" | "EVENT_HIDDEN" | "EVENT_CHANGED" | "EVENT_CANCELLED" | "JOINED" | "COMMENTED";
  read: boolean;
}

export interface ProfileUpdateRequest {
  /** 自己紹介。200字まで(絵文字も1字と数える)。空にすると消える */
  bio?: string;
  displayName?: string;
  /** 参加するイベントの前日に、お知らせのメールを受け取るか */
  reminderMail?: boolean;
}

export interface PublicUser {
  bio: string | null;
  displayName: string;
  iconUpdatedAt: string | null;
  id: string;
}

export interface RecoveryCodes {
  /** リカバリーコード。今だけ見られる(サーバーにはハッシュしか残らない) */
  recoveryCodes: string[];
}

export interface RegisterRequest {
  displayName: string;
  email: string;
  password: string;
}

export interface ReportPage {
  /** 続きを読むときに cursor に渡す値。無ければ null */
  nextCursor: string | null;
  /** 新しい順 */
  reports: ReportResponse[];
}

export interface ReportRequest {
  /** コメントを通報するときだけ入れる */
  commentId?: number;
  detail?: string;
  eventId: number;
  /** 招待リンクから見ているときのコード */
  inviteCode?: string;
  reason: "SPAM" | "INAPPROPRIATE" | "HARASSMENT" | "OTHER";
}

export interface ReportResponse {
  /** 通報されたものを書いた人 */
  author: PublicUser;
  /** 通報されたコメントの文か、イベントの説明 */
  body: string;
  /** イベントへの通報なら null */
  commentId: string | null;
  createdAt: string;
  detail: string | null;
  eventId: string;
  eventTitle: string;
  handled: boolean;
  /** もう非表示にしてあるか */
  hidden: boolean;
  id: string;
  reason: "SPAM" | "INAPPROPRIATE" | "HARASSMENT" | "OTHER";
  reporter: PublicUser;
}

export interface ResendVerificationRequest {
  email: string;
}

export interface ResetPasswordRequest {
  newPassword: string;
  token: string;
}

export interface Restrictions {
  blocked: PublicUser[];
  muted: PublicUser[];
}

export interface SessionResponse {
  createdAt: string;
  current: boolean;
  device: string;
  id: string;
  lastUsedAt: string;
}

export interface Setup {
  /** 秘密の鍵(Base32)。QR コードを読めないときに認証アプリへ手で入れる */
  secret: string;
  /** 認証アプリに読ませる otpauth:// の URI。画面が QR コードにする */
  uri: string;
}

export interface Status {
  /** 有効か */
  enabled: boolean;
  /** まだ使っていないリカバリーコードの数(無効なら0) */
  recoveryCodesLeft: number;
}

export interface UnreadCount {
  count: number;
  /** 管理者にだけ、まだ対応していない通報の数。ほかの人には null */
  openReports: number | null;
}

export interface UpdateRequest {
  currentPassword: string;
  /** 新しいメールアドレス。変えないなら省く */
  email?: string;
  /** 新しいパスワード。変えないなら省く */
  newPassword?: string;
}

export interface UserResponse {
  /** 自己紹介。無ければ null */
  bio: string | null;
  createdAt: string;
  displayName: string;
  email: string;
  /** アイコンを変えた時刻。アイコンが無ければ null */
  iconUpdatedAt: string | null;
  id: string;
  /** 参加するイベントの前日に、お知らせのメールを受け取るか */
  reminderMail: boolean;
}

export interface VerifyEmailRequest {
  token: string;
}

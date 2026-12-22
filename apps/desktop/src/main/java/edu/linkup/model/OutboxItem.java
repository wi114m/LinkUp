package edu.linkup.model;

import java.io.Serializable;

/** Повідомлення в черзі надсилання. Зберігається в зашифрованому локальному кеші. */
public class OutboxItem implements Serializable {

    private static final long serialVersionUID = 1L;

    /** WITHDRAWING — «Скасувати»: повідомлення могло дійти, його треба видалити на сервері. */
    public enum State { QUEUED, SENDING, FAILED, WITHDRAWING }

    /** UUID: за ним сервер упізнає повторну відправку й не створює дубль. */
    public String clientId;
    public String userId;
    public String chatId;
    /** Те, що йде на сервер. У секретному чаті — шифротекст, відкритий текст на диск не потрапляє. */
    public String wire;
    public String replyToId;
    /** Порядок написання. */
    public long seq;
    public long createdAt;
    public State state = State.QUEUED;
    public int attempts;
    public long nextAttemptAt;
    public String error;
    /** Остання спроба зірвалась через мережу. */
    public boolean waitingNetwork;
    /** Відповідь на спробу загубилась: повідомлення могло дійти. */
    public boolean maybeDelivered;
    public String serverId;

    /** Відкритий текст — лише в пам'яті. */
    public transient String plain;
    /** Запит для цього запису саме виконується. */
    public transient boolean busy;
    /** «Скасувати» натиснули, поки запит летів. */
    public transient boolean withdraw;
}

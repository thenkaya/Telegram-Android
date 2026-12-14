package org.telegram.messenger;

import android.text.TextUtils;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

/**
 * VeoraGram auto reply ("away"). It answers a private chat at most once per cooldown,
 * only after the user has been away for a while and only for a person who wrote first.
 * The answer is a text plus the messages that are pinned in Saved Messages.
 */
public class PorGramAutoReply {

    private static final HashMap<String, Long> lastReply = new HashMap<>();

    public static void onNewMessages(final int account, ArrayList<MessageObject> messages) {
        if (messages == null || messages.isEmpty() || !PorGramConfig.autoReplyEnabled()) {
            return;
        }
        final int now = ConnectionsManager.getInstance(account).getCurrentTime();
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        for (int i = 0; i < messages.size(); i++) {
            MessageObject msg = messages.get(i);
            if (msg == null || msg.messageOwner == null || msg.isOutOwner() || msg.messageOwner.action != null) {
                continue;
            }
            // only fresh messages: not history that arrived with a sync
            if (Math.abs(now - msg.messageOwner.date) > 90) {
                continue;
            }
            final long dialogId = msg.getDialogId();
            if (dialogId <= 0 || dialogId == selfId || dialogId == 777000L || DialogObject.isEncryptedDialog(dialogId)) {
                continue;
            }
            TLRPC.User user = MessagesController.getInstance(account).getUser(dialogId);
            if (user == null || user.bot || user.self || user.deleted || user.support) {
                continue;
            }
            if (PorGramConfig.autoReplyExcluded().contains(dialogId)) {
                continue;
            }
            if (PorGramConfig.autoReplyContactsOnly() && !user.contact) {
                continue;
            }
            if (PorGramConfig.autoReplySkipMuted() && MessagesController.getInstance(account).isDialogMuted(dialogId, 0)) {
                continue;
            }
            if (!isAway(account) || !inSchedule()) {
                continue;
            }
            final String key = account + "_" + dialogId;
            final long nowMs = System.currentTimeMillis();
            Long last = lastReply.get(key);
            if (last != null && nowMs - last < PorGramConfig.autoReplyCooldownMin() * 60_000L) {
                continue;
            }
            lastReply.put(key, nowMs);
            sendReply(account, dialogId, user);
        }
    }

    /** True once the app has been in the background for longer than the configured delay. */
    private static boolean isAway(int account) {
        if (!ApplicationLoader.mainInterfacePaused) {
            return false;
        }
        long pausedAt = ConnectionsManager.getInstance(account).getPauseTime();
        if (pausedAt == 0) {
            return false;
        }
        return System.currentTimeMillis() - pausedAt >= PorGramConfig.autoReplyDelayMin() * 60_000L;
    }

    private static boolean inSchedule() {
        if (!PorGramConfig.autoReplyScheduled()) {
            return true;
        }
        Calendar c = Calendar.getInstance();
        int minutes = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int from = PorGramConfig.autoReplyFrom();
        int to = PorGramConfig.autoReplyTo();
        if (from == to) {
            return true;
        }
        if (from < to) {
            return minutes >= from && minutes < to;
        }
        // the window goes through midnight
        return minutes >= from || minutes < to;
    }

    private static void sendReply(final int account, final long dialogId, TLRPC.User user) {
        String text = PorGramConfig.autoReplyText();
        if (!TextUtils.isEmpty(text)) {
            text = text.replace("{имя}", UserObject.getFirstName(user));
            SendMessagesHelper.getInstance(account).sendMessage(
                SendMessagesHelper.SendMessageParams.of(text, dialogId, null, null, null, true, null, null, null, true, 0, 0, null, false));
        }
        if (PorGramConfig.autoReplyUsePinned()) {
            sendPinned(account, dialogId);
        }
    }

    /** Copies the messages pinned in Saved Messages to the chat as new messages of the user. */
    private static void sendPinned(final int account, final long dialogId) {
        final MessagesStorage storage = MessagesStorage.getInstance(account);
        final long selfId = UserConfig.getInstance(account).getClientUserId();
        storage.getStorageQueue().postRunnable(() -> {
            final ArrayList<MessageObject> list = new ArrayList<>();
            try {
                ArrayList<Integer> mids = new ArrayList<>();
                SQLiteCursor cursor = storage.getDatabase().queryFinalized(String.format(Locale.US, "SELECT mid FROM chat_pinned_v2 WHERE uid = %d ORDER BY mid ASC", selfId));
                while (cursor.next()) {
                    mids.add(cursor.intValue(0));
                }
                cursor.dispose();
                if (!mids.isEmpty()) {
                    cursor = storage.getDatabase().queryFinalized(String.format(Locale.US, "SELECT data FROM messages_v2 WHERE uid = %d AND mid IN (%s) ORDER BY mid ASC", selfId, TextUtils.join(",", mids)));
                    while (cursor.next()) {
                        NativeByteBuffer data = cursor.byteBufferValue(0);
                        if (data != null) {
                            TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                            data.reuse();
                            if (message != null) {
                                message.dialog_id = selfId;
                                list.add(new MessageObject(account, message, false, false));
                            }
                        }
                    }
                    cursor.dispose();
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            if (!list.isEmpty()) {
                AndroidUtilities.runOnUIThread(() -> SendMessagesHelper.getInstance(account).sendMessage(list, dialogId, true, false, true, 0, 0L));
            }
        });
    }
}

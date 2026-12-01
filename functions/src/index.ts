import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import {
  onDocumentCreated,
  onDocumentUpdated,
} from "firebase-functions/v2/firestore";

initializeApp();
const db = getFirestore();
const messaging = getMessaging();

async function sendFcmToUser(
  recipientUid: string,
  payload: {
    title: string;
    body: string;
    channelId: string;
    notificationType: string;
    targetId: string;
    senderUid: string;
    senderName: string;
  }
) {
  const userSnap = await db.collection("users").doc(recipientUid).get();
  if (!userSnap.exists) return;
  const fcmToken = userSnap.get("fcmToken") as string | undefined;
  if (!fcmToken) return;

  const settingsSnap = await db.collection("user_settings").doc(recipientUid).get();
  const mutedChatIds = (settingsSnap.get("mutedChatIds") as string[] | undefined) ?? [];
  if (mutedChatIds.includes(payload.targetId)) return;

  await messaging.send({
    token: fcmToken,
    notification: {
      title: payload.title,
      body: payload.body,
    },
    data: {
      notificationType: payload.notificationType,
      targetId: payload.targetId,
      senderUid: payload.senderUid,
      senderName: payload.senderName,
      channelId: payload.channelId,
      title: payload.title,
      body: payload.body,
    },
    android: {
      priority: payload.notificationType === "INCOMING_CALL" ? "high" : "normal",
      notification: {
        channelId: payload.channelId,
        sound: "default",
      },
    },
  });
}

export const onMessageCreatedPush = onDocumentCreated(
  "messages/{messageId}",
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const chatId = data.chatId as string;
    const senderId = data.senderId as string;
    const senderName = (data.senderName as string) || "THE98 User";
    const memberUids = (data.memberUids as string[]) || [];
    const messageType = (data.messageType as string) || "TEXT";
    const text = (data.text as string) || `[${messageType}]`;

    const chatSnap = await db.collection("chats").doc(chatId).get();
    const chatType = (chatSnap.get("chatType") as string) || "DIRECT";
    const chatTitle = (chatSnap.get("title") as string) || senderName;
    const isGroup = chatType === "GROUP" || chatType === "ANNOUNCEMENT";

    const recipients = memberUids.filter((uid) => uid !== senderId);
    await Promise.all(
      recipients.map(async (uid) => {
        const title = isGroup ? `${chatTitle} • ${senderName}` : senderName;
        const notifType = isGroup ? "GROUP_MESSAGE" : "PRIVATE_MESSAGE";
        await sendFcmToUser(uid, {
          title,
          body: text,
          channelId: "the98_messages",
          notificationType: notifType,
          targetId: chatId,
          senderUid: senderId,
          senderName,
        });
      })
    );
  }
);

export const onCallCreatedPush = onDocumentCreated(
  "calls/{callId}",
  async (event) => {
    const data = event.data?.data();
    if (!data) return;
    const callId = event.params.callId;
    const calleeId = data.calleeId as string;
    const callerId = data.callerId as string;
    const callerName = (data.callerName as string) || "THE98 Caller";
    const callType = (data.callType as string) || "AUDIO";

    await sendFcmToUser(calleeId, {
      title: callType === "VIDEO" ? "Incoming Video Call" : "Incoming Audio Call",
      body: `${callerName} is calling you on THE98 CHAT`,
      channelId: "the98_calls",
      notificationType: "INCOMING_CALL",
      targetId: callId,
      senderUid: callerId,
      senderName: callerName,
    });
  }
);

export const onCallUpdatedPush = onDocumentUpdated(
  "calls/{callId}",
  async (event) => {
    const before = event.data?.before.data();
    const after = event.data?.after.data();
    if (!before || !after) return;

    if (before.status === "RINGING" && after.status === "MISSED") {
      const calleeId = after.calleeId as string;
      const callerId = after.callerId as string;
      const callerName = (after.callerName as string) || "THE98 User";
      const callId = event.params.callId;

      await db.collection("notifications").add({
        recipientUid: calleeId,
        senderUid: callerId,
        senderName: callerName,
        notificationType: "MISSED_CALL",
        title: "Missed Call",
        body: `Missed ${String(after.callType || "AUDIO").toLowerCase()} call from ${callerName}`,
        targetId: callId,
        read: false,
        createdAt: FieldValue.serverTimestamp(),
      });
    }
  }
);

export const onFriendRequestCreatedPush = onDocumentCreated(
  "friend_requests/{requestId}",
  async (event) => {
    const data = event.data?.data();
    if (!data) return;
    const toUid = data.toUid as string;
    const fromUid = data.fromUid as string;
    const fromName = (data.fromName as string) || "New Contact";

    await sendFcmToUser(toUid, {
      title: "New Friend Request",
      body: `${fromName} wants to connect on THE98 CHAT`,
      channelId: "the98_social",
      notificationType: "FRIEND_REQUEST",
      targetId: event.params.requestId,
      senderUid: fromUid,
      senderName: fromName,
    });
  }
);

export const onNotificationDocCreatedPush = onDocumentCreated(
  "notifications/{notificationId}",
  async (event) => {
    const data = event.data?.data();
    if (!data) return;
    const notificationType = data.notificationType as string;
    const channelId =
      notificationType === "INCOMING_CALL" || notificationType === "MISSED_CALL"
        ? "the98_calls"
        : notificationType === "GROUP_INVITE" ||
          notificationType === "FRIEND_REQUEST" ||
          notificationType === "STATUS_REPLY"
        ? "the98_social"
        : "the98_messages";

    await sendFcmToUser(data.recipientUid as string, {
      title: data.title as string,
      body: data.body as string,
      channelId,
      notificationType,
      targetId: (data.targetId as string) || "",
      senderUid: data.senderUid as string,
      senderName: data.senderName as string,
    });
  }
);

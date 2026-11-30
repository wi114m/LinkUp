import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { initializeApp, cert } from "npm:firebase-admin@11.11.1/app"
import { getMessaging } from "npm:firebase-admin@11.11.1/messaging"

// 1. Підключаємо ключ Firebase
const firebaseConfig = Deno.env.get('FIREBASE_SERVICE_ACCOUNT');
if (firebaseConfig) {
  const serviceAccount = JSON.parse(firebaseConfig);
  initializeApp({
    credential: cert(serviceAccount)
  });
}

serve(async (req) => {
  try {
    // 2. Читаємо, яке повідомлення щойно додалося в БД
    const payload = await req.json();
    const record = payload.record;

    // 3. Відправляємо пуш ТІЛЬКИ якщо це Глобальний чат (ID = 0)
    // Якщо у тебе ID чату зберігається як текст, то record.chat_id == "0"
    if (record.chat_id != 0 && record.chat_id != "0") {
      return new Response("Not a global chat, skip push.", { status: 200 });
    }

    // 4. Будуємо Пуш-повідомлення
    const message = {
      topic: 'global_chat', // Надсилаємо всім, хто підписаний
      notification: {
        title: 'Глобальний чат 🌍',
        body: 'Нове повідомлення!',
      },
      android: {
        priority: 'high',
      },
    };

    // 5. Відправляємо!
    const response = await getMessaging().send(message);
    console.log('Успішно відправлено:', response);

    return new Response(JSON.stringify({ success: true }), { headers: { 'Content-Type': 'application/json' } });
  } catch (error) {
    console.error('Помилка відправки:', error);
    return new Response(JSON.stringify({ error: error.message }), { status: 500 });
  }
})
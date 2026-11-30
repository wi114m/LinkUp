-- LinkUp: розшифровки голосових повідомлень (кеш розпізнавання, текст зашифровано як і повідомлення)
CREATE TABLE IF NOT EXISTS public.voice_transcripts (
  message_id uuid PRIMARY KEY REFERENCES public.messages(id) ON DELETE CASCADE,
  text       text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.voice_transcripts ENABLE ROW LEVEL SECURITY;   -- доступ лише через Edge Functions (service role)
REVOKE ALL ON public.voice_transcripts FROM anon, authenticated;

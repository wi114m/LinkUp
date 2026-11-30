import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const supabaseUrl = Deno.env.get('SUPABASE_URL')!
const supabaseServiceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY')!
const supabase = createClient(supabaseUrl, supabaseServiceKey)

serve(async (req) => {
  if (req.method !== 'POST') return new Response('Method not allowed', { status: 405 })

  try {
    const payload = await req.json()
    
    // Patreon передає тип події в заголовку
    const eventType = req.headers.get('x-patreon-event')
    
    // Витягуємо email з payload
    const email = payload.data?.attributes?.email
    const status = payload.data?.attributes?.patron_status // 'active_patron', 'declined_patron', 'former_patron'

    if (!email) return new Response('No email found', { status: 200 })

    // 1. Шукаємо користувача в базі LinkUp
    const { data: user, error: userError } = await supabase
      .from('users')
      .select('id')
      .eq('email', email)
      .single()

    if (userError || !user) {
      console.error('User not found in DB:', email)
      return new Response('User not found', { status: 200 })
    }

    // 2. Обробка підписок (Місяць / Рік / Сім'я)
    if (eventType === 'members.create' || eventType === 'members.update') {
      if (status === 'active_patron') {
        // Увімкнути Premium
        await supabase.from('subscriptions').upsert({
          user_id: user.id,
          provider: 'patreon',
          status: 'active',
          plan: 'monthly', // За замовчуванням ставимо місячний (можна розширити логіку для family)
          updated_at: new Date().toISOString()
        }, { onConflict: 'user_id' })
        
        await supabase.from('payments').insert({
          user_id: user.id,
          amount: 3, // Базова сума, можна брати з payload
          status: 'success',
          provider: 'patreon'
        })
      } else if (status === 'former_patron' || status === 'declined_patron') {
        // Вимкнути Premium (якщо підписку скасовано або не пройшла оплата)
        await supabase.from('subscriptions').update({
          status: 'expired',
          updated_at: new Date().toISOString()
        }).eq('user_id', user.id)
      }
    } 
    // 3. Обробка разових покупок з Магазину (План "Засновник")
    else if (eventType === 'orders.create') {
      await supabase.from('subscriptions').upsert({
        user_id: user.id,
        provider: 'patreon',
        status: 'active',
        plan: 'founder',
        updated_at: new Date().toISOString()
      }, { onConflict: 'user_id' })
      
      await supabase.from('payments').insert({
        user_id: user.id,
        amount: 50,
        status: 'success',
        provider: 'patreon'
      })
    }

    return new Response(JSON.stringify({ success: true }), { headers: { "Content-Type": "application/json" } })

  } catch (err) {
    console.error('Webhook error:', err)
    return new Response('Webhook error', { status: 400 })
  }
})
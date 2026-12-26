# Correos de Supabase en español (LogEmAll)

Dónde: Supabase → **Authentication → Emails → Templates**. En cada plantilla pega el **Subject** y, en *Message body* (vista *Source*), el HTML. Pulsa **Save**.

Las variables `{{ .ConfirmationURL }}`, `{{ .Email }}` y `{{ .NewEmail }}` las rellena Supabase; no las cambies.

> Importante: el envío de correos que trae Supabase de serie solo permite unos pocos correos por hora. Para muchos usuarios hará falta un SMTP propio (Authentication → Emails → SMTP Settings), por ejemplo Brevo o Resend, que tienen plan gratis.

## Confirm signup

**Subject**
```
Confirma tu cuenta de LogEmAll
```

**Message body**
```html
<div style="margin:0;padding:32px 16px;background:#0d0d10;font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#fff">
  <div style="max-width:460px;margin:0 auto;background:#161618;border:1px solid #2a2a2d;border-radius:24px;padding:32px 28px">
    <div style="font-size:22px;font-weight:800;margin:0 0 20px">LogEmAll</div>
    <h1 style="font-size:22px;line-height:1.3;margin:0 0 12px;color:#fff">Confirma tu correo</h1>
    <p style="font-size:15px;line-height:1.55;color:#c7c7cc;margin:0 0 24px">Gracias por crear tu cuenta en LogEmAll. Pulsa el botón para confirmar tu correo y empezar a sincronizar tu biblioteca entre dispositivos.</p>
    <a href="{{ .ConfirmationURL }}" style="display:inline-block;background:#fff;color:#000;text-decoration:none;font-weight:700;font-size:15px;padding:14px 24px;border-radius:14px">Confirmar mi correo</a>
    <p style="font-size:12.5px;line-height:1.5;color:#8e8e93;margin:24px 0 0">Si no has creado ninguna cuenta en LogEmAll, ignora este correo.</p>
  </div>
  <p style="max-width:460px;margin:16px auto 0;font-size:11.5px;color:#6e6e73;text-align:center">LogEmAll · <a href="https://reelog.netlify.app/privacidad" style="color:#8e8e93">Privacidad</a></p>
</div>
```

## Reset Password

**Subject**
```
Elige una contraseña nueva para LogEmAll
```

**Message body**
```html
<div style="margin:0;padding:32px 16px;background:#0d0d10;font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#fff">
  <div style="max-width:460px;margin:0 auto;background:#161618;border:1px solid #2a2a2d;border-radius:24px;padding:32px 28px">
    <div style="font-size:22px;font-weight:800;margin:0 0 20px">LogEmAll</div>
    <h1 style="font-size:22px;line-height:1.3;margin:0 0 12px;color:#fff">Cambia tu contraseña</h1>
    <p style="font-size:15px;line-height:1.55;color:#c7c7cc;margin:0 0 24px">Hemos recibido una petición para cambiar la contraseña de tu cuenta de LogEmAll ({{ .Email }}). Pulsa el botón y elige una nueva.</p>
    <a href="{{ .ConfirmationURL }}" style="display:inline-block;background:#fff;color:#000;text-decoration:none;font-weight:700;font-size:15px;padding:14px 24px;border-radius:14px">Elegir contraseña nueva</a>
    <p style="font-size:12.5px;line-height:1.5;color:#8e8e93;margin:24px 0 0">Si no lo has pedido tú, ignora este correo: tu contraseña sigue igual.</p>
  </div>
  <p style="max-width:460px;margin:16px auto 0;font-size:11.5px;color:#6e6e73;text-align:center">LogEmAll · <a href="https://reelog.netlify.app/privacidad" style="color:#8e8e93">Privacidad</a></p>
</div>
```

## Change Email Address

**Subject**
```
Confirma tu nuevo correo en LogEmAll
```

**Message body**
```html
<div style="margin:0;padding:32px 16px;background:#0d0d10;font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#fff">
  <div style="max-width:460px;margin:0 auto;background:#161618;border:1px solid #2a2a2d;border-radius:24px;padding:32px 28px">
    <div style="font-size:22px;font-weight:800;margin:0 0 20px">LogEmAll</div>
    <h1 style="font-size:22px;line-height:1.3;margin:0 0 12px;color:#fff">Confirma el cambio de correo</h1>
    <p style="font-size:15px;line-height:1.55;color:#c7c7cc;margin:0 0 24px">Vas a cambiar el correo de tu cuenta de LogEmAll de {{ .Email }} a {{ .NewEmail }}. Pulsa el botón para confirmarlo.</p>
    <a href="{{ .ConfirmationURL }}" style="display:inline-block;background:#fff;color:#000;text-decoration:none;font-weight:700;font-size:15px;padding:14px 24px;border-radius:14px">Confirmar el cambio</a>
    <p style="font-size:12.5px;line-height:1.5;color:#8e8e93;margin:24px 0 0">Si no has pedido este cambio, ignora este correo.</p>
  </div>
  <p style="max-width:460px;margin:16px auto 0;font-size:11.5px;color:#6e6e73;text-align:center">LogEmAll · <a href="https://reelog.netlify.app/privacidad" style="color:#8e8e93">Privacidad</a></p>
</div>
```

## Magic Link

**Subject**
```
Tu enlace para entrar en LogEmAll
```

**Message body**
```html
<div style="margin:0;padding:32px 16px;background:#0d0d10;font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#fff">
  <div style="max-width:460px;margin:0 auto;background:#161618;border:1px solid #2a2a2d;border-radius:24px;padding:32px 28px">
    <div style="font-size:22px;font-weight:800;margin:0 0 20px">LogEmAll</div>
    <h1 style="font-size:22px;line-height:1.3;margin:0 0 12px;color:#fff">Entra en LogEmAll</h1>
    <p style="font-size:15px;line-height:1.55;color:#c7c7cc;margin:0 0 24px">Pulsa el botón para entrar en tu cuenta de LogEmAll. El enlace caduca en poco tiempo y solo sirve una vez.</p>
    <a href="{{ .ConfirmationURL }}" style="display:inline-block;background:#fff;color:#000;text-decoration:none;font-weight:700;font-size:15px;padding:14px 24px;border-radius:14px">Entrar en LogEmAll</a>
    <p style="font-size:12.5px;line-height:1.5;color:#8e8e93;margin:24px 0 0">Si no has intentado entrar, ignora este correo.</p>
  </div>
  <p style="max-width:460px;margin:16px auto 0;font-size:11.5px;color:#6e6e73;text-align:center">LogEmAll · <a href="https://reelog.netlify.app/privacidad" style="color:#8e8e93">Privacidad</a></p>
</div>
```

## Invite user

**Subject**
```
Te han invitado a LogEmAll
```

**Message body**
```html
<div style="margin:0;padding:32px 16px;background:#0d0d10;font-family:-apple-system,Segoe UI,Roboto,Helvetica,Arial,sans-serif;color:#fff">
  <div style="max-width:460px;margin:0 auto;background:#161618;border:1px solid #2a2a2d;border-radius:24px;padding:32px 28px">
    <div style="font-size:22px;font-weight:800;margin:0 0 20px">LogEmAll</div>
    <h1 style="font-size:22px;line-height:1.3;margin:0 0 12px;color:#fff">Te damos la bienvenida a LogEmAll</h1>
    <p style="font-size:15px;line-height:1.55;color:#c7c7cc;margin:0 0 24px">Te han invitado a crear una cuenta en LogEmAll para llevar la cuenta de tus películas y series. Pulsa el botón para aceptar.</p>
    <a href="{{ .ConfirmationURL }}" style="display:inline-block;background:#fff;color:#000;text-decoration:none;font-weight:700;font-size:15px;padding:14px 24px;border-radius:14px">Aceptar la invitación</a>
    <p style="font-size:12.5px;line-height:1.5;color:#8e8e93;margin:24px 0 0">Si no esperabas esta invitación, ignora este correo.</p>
  </div>
  <p style="max-width:460px;margin:16px auto 0;font-size:11.5px;color:#6e6e73;text-align:center">LogEmAll · <a href="https://reelog.netlify.app/privacidad" style="color:#8e8e93">Privacidad</a></p>
</div>
```

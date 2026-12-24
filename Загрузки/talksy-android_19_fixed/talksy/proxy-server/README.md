# Talksy Proxy (TLP1)

Собственный прокси Talksy: меняет ваш IP и пересылает **зашифрованный** трафик. Без обфускации.
Содержимое прокси прочитать не может: приложение ведёт TLS напрямую с сервером Talksy, а прокси лишь соединяет два конца.

## Как устроен
1. Приложение подключается к прокси и шлёт: `TLP1 | время | nonce | адрес назначения | HMAC-SHA256(секрет)`.
2. Верный HMAC → прокси отвечает байтом `0x01` и пересылает байты туда и обратно. Неверный → соединение молча закрывается.
3. Пересылка возможна только на адреса из `--allow` (открытым прокси он не является), есть защита от повтора и лимиты соединений.
4. Работает только при HTTPS-адресе сервера. При `http://` приложение прокси не использует, чтобы он не мог читать трафик.

## Запуск
```bash
sudo cp talksy_proxy.py /opt/talksy_proxy.py
python3 -c "import secrets;print(secrets.token_hex(16))"   # секрет
python3 /opt/talksy_proxy.py --listen 0.0.0.0:8443 --secret СЕКРЕТ --allow api.ваш-сайт.ru:443
```
systemd (`/etc/systemd/system/talksy-proxy.service`):
```ini
[Unit]
Description=Talksy Proxy
After=network.target
[Service]
ExecStart=/usr/bin/python3 /opt/talksy_proxy.py --listen 0.0.0.0:8443 --secret СЕКРЕТ --allow api.ваш-сайт.ru:443
Restart=always
DynamicUser=yes
NoNewPrivileges=yes
[Install]
WantedBy=multi-user.target
```
`sudo systemctl enable --now talksy-proxy` и откройте порт 8443 в файрволе.

## В приложении
Настройки → Прокси → «Свой Talksy-прокси»: адрес, порт, секрет — или вставьте ссылку `talksy://proxy?server=IP&port=8443&secret=СЕКРЕТ`
в поле «Адрес сервера». Кнопка «Скопировать ссылку» делится настройками с друзьями.

Звонки (WebRTC/TURN) через этот прокси не идут: для скрытия IP в звонках есть отдельный переключатель «Скрывать IP в звонках».

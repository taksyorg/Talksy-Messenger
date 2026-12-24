#!/usr/bin/env python3
"""
Talksy Proxy (TLP1) — собственный прокси-ретранслятор Talksy, без обфускации и без чтения трафика.

Что делает: клиент приложения подключается к прокси, доказывает знание секрета (HMAC) и получает
«трубу» до разрешённого адреса (по умолчанию — API-сервер Talksy). Внутри трубы идёт обычный TLS-трафик
приложения, согласованный напрямую с сервером Talksy: прокси видит только размеры и время пакетов,
НЕ видит содержимое и не умеет его расшифровать. Для сервера Talksy вы приходите с IP прокси.

Безопасность:
  * без верного HMAC соединение молча закрывается (прокси нельзя найти сканированием и использовать как открытый);
  * защита от повтора (метка времени ±120 с + запоминание nonce);
  * ретрансляция только на адреса из белого списка (--allow), открытым прокси не является;
  * лимиты соединений на IP и всего, таймауты;
  * содержимое не пишется в логи, ведутся лишь счётчики.

Установка (Ubuntu):
  sudo cp talksy_proxy.py /opt/talksy_proxy.py
  python3 -c "import secrets;print(secrets.token_hex(16))"          # получить секрет
  /usr/bin/python3 /opt/talksy_proxy.py --listen 0.0.0.0:8443 --secret <СЕКРЕТ> --allow api.ваш-сайт.ru:443
  # systemd: ExecStart=/usr/bin/python3 /opt/talksy_proxy.py --listen 0.0.0.0:8443 --secret ... --allow ...
  # В приложении: Настройки → Прокси → Talksy: адрес, порт, секрет — или ссылка вида
  #   talksy://proxy?server=IP&port=8443&secret=СЕКРЕТ
"""
import argparse
import asyncio
import collections
import hashlib
import hmac
import logging
import random
import struct
import time

MAGIC = b"TLP1"
MAX_SKEW = 120
BUF = 65536
log = logging.getLogger("talksy_proxy")


class Stats:
    def __init__(self):
        self.accepted = self.rejected = self.active = 0
        self.up = self.down = 0


class Server:
    def __init__(self, secret: bytes, allow, max_conns=2000, per_ip=60, idle=300):
        self.secret, self.allow = secret, set(allow)
        self.max_conns, self.per_ip, self.idle = max_conns, per_ip, idle
        self.seen = collections.OrderedDict()
        self.per = collections.Counter()
        self.stats = Stats()

    def _replayed(self, nonce: bytes, now: float) -> bool:
        while self.seen and next(iter(self.seen.values())) < now - 2 * MAX_SKEW:
            self.seen.popitem(last=False)
        if nonce in self.seen:
            return True
        self.seen[nonce] = now
        return False

    @staticmethod
    def mac(secret: bytes, body: bytes) -> bytes:
        return hmac.new(secret, MAGIC + body + b"talksy-proxy-v1", hashlib.sha256).digest()

    async def _drop(self, writer):
        """Молчаливое закрытие со случайной задержкой — зондирующему не за что зацепиться."""
        await asyncio.sleep(random.uniform(0.2, 1.5))
        try:
            writer.close()
        except Exception:
            pass

    async def handle(self, reader, writer):
        peer = writer.get_extra_info("peername") or ("?", 0)
        ip = peer[0]
        if self.stats.active >= self.max_conns or self.per[ip] >= self.per_ip:
            self.stats.rejected += 1
            return await self._drop(writer)
        self.per[ip] += 1
        self.stats.active += 1
        up = None
        try:
            try:
                head = await asyncio.wait_for(reader.readexactly(4 + 8 + 16 + 1), 6)
                ts, = struct.unpack(">Q", head[4:12])
                nonce = head[12:28]
                hl = head[28]
                rest = await asyncio.wait_for(reader.readexactly(hl + 2 + 32), 6)
            except Exception:
                self.stats.rejected += 1
                return await self._drop(writer)
            host = rest[:hl]
            port, = struct.unpack(">H", rest[hl:hl + 2])
            given = rest[hl + 2:]
            body = head[4:] + rest[:hl + 2]
            now = time.time()
            ok = (head[:4] == MAGIC and abs(now - ts) <= MAX_SKEW
                  and hmac.compare_digest(given, self.mac(self.secret, body)) and not self._replayed(nonce, now))
            target = f"{host.decode('ascii', 'ignore').lower()}:{port}"
            if not ok or target not in self.allow:
                self.stats.rejected += 1
                return await self._drop(writer)
            try:
                up_r, up_w = await asyncio.wait_for(asyncio.open_connection(host.decode(), port), 8)
            except Exception:
                self.stats.rejected += 1
                writer.write(b"\x00")
                await writer.drain()
                return
            up = up_w
            for w in (writer, up_w):
                s = w.get_extra_info("socket")
                if s:
                    try:
                        import socket
                        s.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                    except Exception:
                        pass
            writer.write(b"\x01")
            await writer.drain()
            self.stats.accepted += 1

            async def pipe(r, w, is_up):
                try:
                    while True:
                        data = await asyncio.wait_for(r.read(BUF), self.idle)
                        if not data:
                            break
                        if is_up:
                            self.stats.up += len(data)
                        else:
                            self.stats.down += len(data)
                        w.write(data)
                        await w.drain()
                except Exception:
                    pass
                finally:
                    try:
                        w.close()
                    except Exception:
                        pass

            await asyncio.gather(pipe(reader, up_w, True), pipe(up_r, writer, False))
        finally:
            self.stats.active -= 1
            self.per[ip] -= 1
            if self.per[ip] <= 0:
                del self.per[ip]
            for w in (writer, up):
                try:
                    if w:
                        w.close()
                except Exception:
                    pass


async def report(srv: Server):
    while True:
        await asyncio.sleep(300)
        s = srv.stats
        log.info("active=%d accepted=%d rejected=%d up=%dMB down=%dMB", s.active, s.accepted, s.rejected, s.up >> 20, s.down >> 20)


async def main():
    ap = argparse.ArgumentParser(description="Talksy Proxy (TLP1)")
    ap.add_argument("--listen", default="0.0.0.0:8443")
    ap.add_argument("--secret", required=True, help="секрет (hex или любая строка)")
    ap.add_argument("--allow", action="append", required=True, help="host:port, куда разрешено ретранслировать (можно несколько)")
    ap.add_argument("--max-conns", type=int, default=2000)
    ap.add_argument("--per-ip", type=int, default=60)
    a = ap.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(message)s")
    host, port = a.listen.rsplit(":", 1)
    srv = Server(a.secret.encode(), [x.lower() for x in a.allow], a.max_conns, a.per_ip)
    server = await asyncio.start_server(srv.handle, host, int(port), limit=BUF, backlog=512)
    log.info("Talksy proxy on %s, allow=%s", a.listen, sorted(srv.allow))
    asyncio.create_task(report(srv))
    async with server:
        await server.serve_forever()


if __name__ == "__main__":
    try:
        asyncio.run(main())
    except KeyboardInterrupt:
        pass

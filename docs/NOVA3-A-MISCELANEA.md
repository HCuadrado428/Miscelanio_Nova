# Llevar lo de Nova 3 a Miscelánea — diseño

## Por qué
El dueño quiere en Miscelánea (Forge 1.20.1, para otro servidor) lo que se ha hecho en **Nova 3**
(Fabric 1.20.1, https://github.com/HCuadrado428/Nova-3, rama `main`; copia local en `/home/claude/nova-3`):
el móvil rehecho, el panel de admins, las pociones nuevas y los peluches del staff. Nova 3 nació rehaciendo
y mejorando lo de Miscelánea; ahora lo mejorado vuelve aquí.

Respuestas del dueño:
- **Qué:** móvil entero (sustituye al de Miscelánea), panel de admins, pociones nuevas (sustituyen a las de
  Miscelánea que se repiten) y peluches del staff.
- **Datos viejos del móvil:** «no importa» → decisión: se importa **lo fácil** (saldo del banco y, si el formato
  lo permite sin riesgo, contactos/fotos); lo demás empieza de cero. Nunca se borran los datos viejos: se dejan
  donde están por si hay que volver.
- **Cómo:** una rama por sistema y PRs por partes, con CI y capturas.

## Ramas
Todas salen de `main` (1.3.2) y los PRs van contra `main`, **sin fusionar** hasta que el dueño lo pruebe.
No se toca `mod_version`. Encadenadas cuando una dependa de otra:
1. `nova-base` — base común (config, red, archivos seguros, datos guardados, pruebas) + **peluches**.
2. `nova-movil-1` — móvil: base de apps, agenda, chats, banco/cajero, reloj, ajustes, linterna.
3. `nova-movil-2` — cámara/selfie/palo, fotos, vídeos, Minegram, mapa/ubicación.
4. `nova-movil-3` — llamadas y videollamadas (Simple Voice Chat, que Miscelánea ya usa).
5. `nova-panel` — panel de admins: rangos, creativo limitado, vanish, mundo, eventos (piñata, carrera, tesoro),
   moderación, reportes (con la app Ayuda).
6. `nova-pociones` — tandas 1 y 3.

## Cómo se porta (Fabric → Forge 1.20.1, mismos nombres de Mojang)
- Paquetes: `com.miscelanea.<sistema>` como pide `CLAUDE.md` (el móvil nuevo **sustituye** a `com.miscelanea.movil`;
  lo viejo que no se use se borra en la rama que lo sustituye).
- Registro `Registry.register` → `DeferredRegister`; eventos de Fabric → eventos de Forge; red de Fabric →
  `ModNetwork` (`SimpleChannel`), validando todo en el servidor como en Nova 3; `Config.SERVIDOR` → `ConfigServidor`.
- Mixins: los de Nova 3 sirven casi tal cual (mismos nombres); se revisan con `mixin-reviewer`; nada de `@Redirect`.
- Las **pruebas** de Nova 3 (GameTests) se pasan a GameTests de Forge (`@GameTestHolder("miscelanea")`), y la
  prueba en el juego de Nova 3 (`PruebaCI` + `Pasos`) se adapta a la CI «Probar en el juego» de Miscelánea, con
  capturas.
- **Se conserva todo lo que Nova 3 aprendió de sus revisiones** (permisos, topes, privacidad, vanish, registro).
- Lo de Miscelánea que Nova 3 **no** tiene (p. ej. notas de voz, clips, caras, apps propias, pociones de voz,
  cualquier cosa que use las canciones) **no se pierde en silencio**: se apunta en la lista de abajo y se
  conserva enchufado al móvil nuevo como app, o se pregunta al dueño.

## Lista de diferencias
(La rellena la rama `nova-base`: qué tiene cada lado, qué se sustituye, qué se conserva, qué datos se importan.)

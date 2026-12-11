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
No se toca `mod_version`. Encadenadas cuando una dependa de otra (ajustado por `nova-base`, ver «Orden» abajo):
1. `nova-base` — base común (config, red, archivos seguros, datos guardados, GameTests, CI de `nova-*`, prueba en el
   juego enchufable) + **peluches**. Hecha.
2. `nova-movil-1` — móvil: base de apps, agenda, chats, banco/cajero (con la importación del saldo), reloj, ajustes,
   linterna; borra el móvil viejo y saca de él la prueba vieja (ver «La prueba en el juego vieja»).
3. `nova-movil-2` — cámara/selfie/palo, fotos (con la importación de la galería), vídeos, Minegram, mapa/ubicación,
   marco de fotos y app Cámaras (vigilancia) enchufada al móvil nuevo.
   **Hecho así:** también trae las notas de voz (`movil.voz.NotasVoz`, adjunto `voz` de los chats nuevos) y el sonido
   de los vídeos (`.vid` versión 2, MVZ al final), los filtros viejos y el flash que deslumbra; los clips `.mvd` no se
   traen. El puente viejo (`AppsViejas`, `MovilServidor`, `PuenteViejo`) queda **solo para las llamadas**.
4. `nova-movil-3` — llamadas y videollamadas (Simple Voice Chat, que Miscelánea ya usa) y, si el dueño quiere, notas
   de voz y sonido en los vídeos.
5. `nova-panel-1` — panel de admins: jugadores, rangos, creativo limitado, vanish, mundo, eventos (piñata, carrera,
   tesoro). Solo necesita `nova-base`.
6. `nova-panel-2` — moderación (fotos, vídeos, chats, Minegram), reportes con la app Ayuda y sección Móviles. Necesita
   `nova-movil-2` (y `nova-movil-3` para las llamadas).
7. `nova-pociones` — tandas 1 y 3 (con las preguntas de abajo resueltas). Solo necesita `nova-base`.

### Orden
`nova-base` → `nova-movil-1` → `nova-movil-2` → `nova-movil-3` → `nova-panel-2`. En paralelo, cuando se quiera:
`nova-panel-1` y `nova-pociones` (no dependen del móvil). El panel se parte en dos porque la mitad (moderar fotos,
vídeos y chats; reportes con la app Ayuda; ver móviles) no tiene sentido sin el móvil nuevo y la otra mitad sí.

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
(Hecha en `nova-base` mirando `com.miscelanea.*` en `main` 1.3.2 y Nova 3 `main` cf01825.) **S** = se sustituye por lo
de Nova 3; **C** = se conserva (y cómo se enchufa); **P** = hay que preguntar al dueño (pregunta al final).

### Móvil (`com.miscelanea.movil` + `client.movil`, ~21.000 líneas) frente a `com.nova3.movil` y sus apps
Miscelánea tiene un móvil de una pieza: un canal propio (`miscelanea:movil`, 48 tipos de paquete numerados),
`MovilServidor` con un `switch` gigante y vistas en `client/movil/Vistas*.java`. Nova 3 es una base con apps
enchufables (`Apps.registrar`, `MovilRed.alRecibir`, `DatosMovil.app(...)`). Se porta la base y las apps de Nova 3
encima de `base.Canal`/`base.DatosGuardados`; lo de Miscelánea que Nova 3 no tiene se vuelve app o pieza enchufable.

| Miscelánea | Nova 3 | Qué se hace |
|---|---|---|
| Objeto `miscelanea:movil`, color en NBT `Color`, receta de tinte (`MovilTinteReceta`) | igual (`Color`, misma receta) | **S**, pero el objeto **se sigue llamando `miscelanea:movil`** (y `cajero`, `marco_foto`): así los móviles que ya hay en inventarios y cofres siguen valiendo y con su color |
| Pantalla y vistas propias (`Ui`, `Vista`, `MovilScreen`) | `MovilScreen` + `Vista` por app | **S** |
| Agenda automática (todos los que tienen perfil) con **número de teléfono** de 3-4 cifras y «llamar a un número» | agenda automática (los que llevan móvil), **sin números** | **S** (sin números) — **P1** |
| Chats (individuales y de grupo, fotos adjuntas, leídos) | Chats (+ grupos, permisos, privacidad, topes) | **S**; el historial viejo no se importa (el dueño: «no importa») |
| **Notas de voz** en los chats (`NotasVoz`, Opus, `miscelanea_movil/voz/*.mvz`) | no hay | **C** como tipo de adjunto de los chats nuevos en `nova-movil-3` (necesita Simple Voice Chat) — **P2** |
| Cámara: filtros, zoom, horizontal, temporizador, flash que deslumbra | cámara + selfie + palo selfie | **S**; los filtros y el flash que deslumbra se mantienen si Nova no los tiene — **P3** |
| Vídeos cortos (`Clips`, `.mvd`) **con sonido** del micro (SVC) | vídeos (`.vid`) **sin sonido**, validados y recomprimidos en el servidor | **S**; el sonido se añade en `nova-movil-3` si el dueño quiere — **P2** |
| Galería (`miscelanea_movil/fotos/<uuid>/<id>.jpg`) | fotos con índice (`DatosFotos`), miniaturas, topes de disco | **S**, con **importación** de las fotos viejas (abajo) |
| **Marco de fotos** (bloque `marco_foto`) | no hay | **C**: el bloque se queda y las fotos nuevas salen del almacén nuevo (`nova-movil-2`); los marcos ya puestos apuntan a una copia propia en `miscelanea_movil/adjuntos/` (lista `marcos` de `miscelanea_movil.dat`), que el marco nuevo tiene que seguir sirviendo |
| Minegram (`MinegramDatos`, `miscelanea_minegram.dat`, fotos en `miscelanea_movil/minegram/`) | Minegram (moderación, topes, privacidad) | **S**, empieza de cero; lo viejo se queda en el disco |
| Mapa: puntos y caché del mapa **en el cliente** (`config/miscelanea_movil_mapa/`), ubicación compartida | puntos en el servidor (`DatosMapa`), explorado en el cliente | **S**; los puntos viejos están en el PC de cada uno: no se pueden importar desde el servidor |
| Llamadas de voz y vídeo (grupo, espera, manos libres, silencio; `MovilVozPlugin` de SVC) | llamadas y videollamadas (fase 8) | **S** en `nova-movil-3` |
| Banco: saldo, Bizum, historial (`miscelanea_banco.dat`), **OmegaChips** (si está instalado, el saldo va en chips de cobre/hierro/oro/diamante), **enviar objetos** a otro jugador, **fichas de recreativa** en el cajero, `/miscelanea banco ver/dar/quitar` | banco: saldo (tope 999.999.999.999), Bizum con tope diario, historial paginado, escrito al disco en cada tic con cambios, solo **esmeraldas** | **S** con **importación del saldo**; las fichas del cajero y el comando de admin **C** (se enchufan al banco nuevo); OmegaChips **P4**; enviar objetos **P5** |
| Reloj con alarma; ajustes: fondo, tono, **tono por contacto**, silencio | reloj con alarma; ajustes: fondo | **S**; tonos y silencio: **P6** |
| Linterna con `minecraft:light` y registro `miscelanea_linterna.dat` | linterna con bloque de luz propio (`LuzBlock`) que se limpia solo | **S**; `nova-movil-1` quita una vez las luces viejas que diga `miscelanea_linterna.dat` (restos de un cierre brusco) |
| App **Cámaras** (vigilancia, `client/camaras`) | no hay | **C**: app enchufada al móvil nuevo (`Apps.registrar(new AppMovil("camaras", …))`) en `nova-movil-2`; el sistema de cámaras no se toca |
| **Caras de CPM** en contactos y llamadas (`Caras`, la cabeza del modelo de Customizable Player Models) | cabeza de la piel (y `Cara` en llamadas: giro, casco, cielo) | **P7** |
| Pose al usarlo (`AnimMovil`, player-animator) y el móvil en la mano (`MovilManoLayer`) | lo suyo | se mira en `nova-movil-1`: se queda lo que mejor se vea en las capturas |
| Logros (`LogrosMiscelanea.dar(…, "movil_…")`) | no hay | **C**: las apps nuevas siguen dando los mismos logros |
| App Ayuda (reportes) | sí (con el panel) | entra con `nova-panel-2` |

Lo que usa el móvil viejo desde fuera y hay que recolocar al borrarlo: `client/rave` (`MovilCaptura`, `ClipCliente`,
`NotasVozCliente` para la pantalla de vídeo y la captura del PC), `client/armasfuego/rifle/RifleCliente`,
`client/pociones/EcoCliente`, `mixin/GameRendererMixin` (`MovilCaptura`), `rave/RaveRed`, `client/camaras`,
`ConfigServidor` (`MovilConfig`), `ModBlocks` (`MarcoFotoBlock`), `PruebasComando`.

#### La prueba en el juego vieja
`client/movil/PruebaCI.java` (7.168 líneas, `-Dmiscelanea.prueba=true`, la de `probar.yml` en `main`) prueba **todo el
mod**, no solo el móvil (feria, armas, rave, pociones, cámaras…). Al borrar `client/movil`, `nova-movil-1` tiene que
sacarla de ese paquete (a `client/prueba/PruebaVieja.java`, tal cual) y quitarle solo los pasos del móvil viejo, que
pasan a `client/prueba/Pasos` con capturas nuevas. Las ramas `nova-*` usan la nueva (`client/prueba/PruebaCI` +
`Pasos`, `-Dmiscelanea.prueba.nova=true`).

### Datos viejos del móvil: dónde están y qué se importa
Nunca se borra ni se escribe nada viejo: se lee una vez y se deja una marca en el archivo nuevo.

| Archivo viejo (en la carpeta del mundo) | Formato | Qué se hace |
|---|---|---|
| `data/miscelanea_banco.dat` | `cuentas`: lista de `{u: UUID, s: saldo (long), h: [{t, k: tipo, o: UUID, on: nombre, c: cantidad, x: texto}]}` (máx. 50 movimientos) | **Se importa el saldo** (`nova-movil-1`): el banco nuevo va en **otro archivo** (`data/miscelanea_banco_nova.dat`: el viejo tiene `cuentas` como lista y el nuevo como mapa, no pueden convivir en uno). Al abrirlo la primera vez sin la marca `importado`, suma a cada cuenta su saldo viejo (recortado a `[0, tope]`), apunta un movimiento «Traspaso del banco anterior» y deja la marca (`importado: {cuando, cuentas, total}`). El historial viejo no se trae (sigue en su archivo). Si el archivo viejo está roto, no se importa nada y se avisa. Sin riesgo: solo se suma una vez, con GameTests (con marca, sin marca, roto, saldo imposible). **Ojo con P4** (las unidades) |
| `data/miscelanea_movil.dat` | `perfiles`: `{id, n: nombre, num: número, sil, tono, fondo, alarma, sigFoto, fotos: [{id, t, ms}], llamadas: [...], leido, tonos: [{u, t}]}`; `chats`: `{id, g, n, sec, miembros, msgs: [{s, de, t, x, a, v, vms, onda}]}` | **Contactos: no hay nada que importar**: en los dos móviles la agenda es automática (no hay contactos guardados a mano). Se puede traer el **fondo** y la **alarma** de cada perfil (fácil, `nova-movil-1`). Los números, tonos y registro de llamadas se quedan (P1, P6). Los chats no se importan |
| `miscelanea_movil/fotos/<uuid>/<id>.jpg` (+ `.mvd` vídeos) | JPEG/PNG sueltos, el índice en `perfiles[].fotos` | **Se importan las fotos** (`nova-movil-2`): por cada foto (no vídeo, `ms == 0`) de cada perfil, se lee el archivo y pasa por el **mismo camino que una foto subida** (validar, recomprimir, miniatura, id nuevo al azar), respetando los topes de disco (lo que no quepa se salta y se apunta en el registro). Marca `importado` en el índice nuevo. Los vídeos `.mvd` no (formato y sonido distintos) |
| `miscelanea_movil/adjuntos/`, `minegram/`, `voz/`, `data/miscelanea_minegram.dat` | adjuntos de chats, Minegram, notas de voz | no se importan (empiezan de cero); se quedan en el disco |
| `data/miscelanea_linterna.dat` | luces `minecraft:light` puestas | se usan una vez para quitar luces que se quedaron (arriba) |

### Pociones
Miscelánea ya tiene casi todas las de la tanda 1 y parte de la 3 (Nova 3 nació rehaciéndolas). Los **ids de efecto
coinciden** (`miscelanea:gigante` ⇄ `nova3:gigante`…), así que al sustituir el código, quien tenga el efecto o una botella
lo sigue teniendo. Los **ids de las botellas no**: Miscelánea usa `<id>_largo` (y `long_cupido`/`strong_cupido`,
`fantasma_largo`), Nova 3 `<id>_larga`/`<id>_fuerte`. `nova-pociones` **mantiene los ids de Miscelánea** para las que ya
existen (las botellas guardadas siguen valiendo) y usa `_largo`/`_fuerte` en las nuevas; si alguna cambia de nombre,
`MissingMappingsEvent` la remapea.

| Poción | Miscelánea | Nova 3 | Qué se hace |
|---|---|---|---|
| gigante, enano | efecto + botellas de creativo; tamaño con Forge y `compat/TallaPehkui` (Pehkui/CPM) | tanda 1, mixins propios sin Pehkui, nunca te asfixias al encoger, con receta | **S**; hay que comprobar que convive con Pehkui/CPM (P8) |
| espejismo, ecolocalización, sed de sangre, niebla viviente | efecto + botellas de creativo (`/miscelanea espejismo`) | tanda 1 (las dos primeras y niebla con receta; espejismo y sed solo admins) | **S** |
| cupido, enemigo | `effect/`, con receta (pétalos; cupido + ojo fermentado) | tanda 1, topes contra jugadores | **S** (las recetas viejas se mantienen si no chocan) |
| fantasma | `tortura/efectos`, botellas solo de creativo | tanda 3, solo admins | **S** |
| miedo | `tortura/efectos`: lo dan la granada de miedo, el dardo, el gas y el espantapájaros; poción que sale del destilador del laboratorio | tanda 3, solo admins | **S** el efecto; granada, dardo, gas, espantapájaros y destilador **C** (dan el efecto nuevo) — P9 |
| mareo | poción con náusea de vanilla (sale del destilador del laboratorio) | efecto propio, con receta | **S** (el destilador da la nueva) |
| controles cambiados | broma: `pocion_controles` arrojadiza propia (`bromas/`) | tanda 3, poción arrojadiza «corrompiendo el mareo» | **S** el efecto; el objeto broma **C** (lanza el efecto nuevo) |
| sedante | jeringa (`sedante/`), efecto `sedante` instantáneo + `sedado`, poción del destilador del laboratorio | lento; el fuerte duerme (no cuenta para la noche) | **P10** |
| estática | sistema enorme (`estatica/`: poderes, Señal, charcos, tentáculos, pantallas, 60 opciones) | chispas y calambre | **C** la de Miscelánea; la de Nova 3 no se trae (o con otro id) — **P11** |
| rebote, luna, pies de hielo, burbuja, camaleón, huellas, imán, sepia, visión térmica, ciego al color | no hay | nuevas | **se añaden** |
| helio, tartamudeo, ventilador, borrachera (`voz/`) | sí | tanda 2 (sin hacer en Nova 3) | **C** tal cual |
| uwu, duende, pantalla al revés (`bromas/`), glitch, mordisco venenoso y desangrado (`dream/`), ubercarga, pringado, sedado | sí | no hay | **C** tal cual |

### Peluches
Mismos siete (`doug`, `nikki`, `aaron`, `nova`, `yayi`, `cloud`, `kyo`; el de Kaneis ya se quitó en 1.3.2), **modelos,
texturas, estados y modelos de objeto idénticos** (lo único distinto es `render_type`, que en Forge sí hace falta).
Nova 3 tenía tres arreglos que Miscelánea no: **traídos en `nova-base`** con sus GameTests:
1. un peluche que aparece ya cansado (pistón, comando) no descansaba nunca;
2. lanzado sobre alguien que no se mueve, botaba y chillaba hasta medio minuto;
3. en la mano secundaria no espantaba a los fantasmas.
Miscelánea tiene de más los logros (`peluche_abrazo`, `peluche_agotado`, `peluche_lanzado`), la máquina de garra y la
vitrina: se quedan.

### Admins, rangos y vanish
Miscelánea **no tiene** panel, rangos ni vanish: solo comandos de op (`/miscelanea banco`, `/miscelanea voz`,
`/miscelanea espejismo`, `/miscelanea pruebas`, `/miscelanea ranking`) y moderación de Minegram por op (nivel 2).
El panel de Nova 3 entra entero (`nova-panel-1` y `-2`), sin sustituir nada; los comandos de op se quedan. El creativo
limitado de los rangos tiene que conocer las pestañas de Miscelánea (9) y su lista de «solo admins» (bromas, glitch,
estática, armas…) — **P12**.

**Hecho en `nova-panel-1`** y pendiente para otras ramas:
- **Premios en dinero de la búsqueda y la carrera:** el panel llega antes que el banco nuevo, así que por ahora los
  premios son solo objetos. `nova-movil-1` lo enchufa con una línea al registrar el banco:
  `Premio.banco = (j, cuanto, concepto, autor) -> Banco.mover(j.server, j.getUUID(), cuanto, concepto, autor);`
  (con eso el panel ya ofrece la casilla del dinero; los topes están en `eventos.competir.*`).
- **Vanish en el móvil:** la regla de los chats está en `Vanish.dejaAbrirChat`; la agenda y los chats nuevos la tienen
  que usar (y portar sus GameTests de `AdminPruebas` de Nova 3, que aquí no se traen sin el móvil).
- **Bloquear acciones del panel** (congelados, para `nova-panel-2`): `PanelRed.bloquear(...)`.
- **Vanish en el móvil viejo (arreglo mínimo):** `MovilServidor.alcanzable(quien, id)` hace que quien no puede ver a un
  admin en vanish le vea desconectado en la agenda y no pueda llamarle ni mandarle objetos (`Llamadas`, `Banco.objeto`).
  `nova-movil-1` sustituye ese móvil: la regla pasa a la agenda, las llamadas y el banco nuevos (y sus GameTests a
  `RevisionPanelPruebas.movilVeDesconectadoAlDelVanish`).
- **Creativo limitado y pociones:** `Creativo` tiene una lista de vetos enchufable. El de Miscelánea
  (`Creativo.pocionVetada`) va por id de efecto (`miscelanea:sed_de_sangre`, `miscelanea:fantasma`), así que sigue valiendo
  cuando `nova-pociones` sustituya las clases; al juntar las dos ramas basta una línea al registrar las pociones:
  `Creativo.vetar(Pociones::vetadaEnCreativo);`. Las claves propias de los objetos (su estado, su color) se enchufan con
  `Creativo.permitirClave(...)`; las de Miscelánea están en `admin/CreativoMiscelanea`.
- **Moverse sin que cuente como teletransporte** para la búsqueda y la carrera: `Competicion.sinContar(entidad, () -> ...)`
  alrededor del `teleportTo` (lo usan la tirolina, el gancho del rifle, los asientos de la feria, la pista de baile y el
  laberinto). El anillo de Medianoche y la ocarina sí cuentan: son teletransportes de verdad.

### La base que deja `nova-base` (`com.miscelanea.base`)
- `ArchivoSeguro`: copia `.bien` del último arranque sano y `.roto-<fecha>` si no se lee.
- `DatosGuardados`: `abrir(servidor, "miscelanea_x", DatosX::new)`, con versión, lo desconocido conservado, por tandas
  (`base.datos.segundos_entre_escrituras`) y sin escribir nunca encima de un archivo roto.
- `Canal` + `CanalPacket` (dos paquetes al final de `ModNetwork`) y `client.base.CanalCliente`: el patrón de dos
  sentidos de Nova 3 (`MovilRed`/`PanelRed`) para todos los sistemas: `Canal.crear("movil")`, `puede`, `bloqueado`,
  `alRecibir`, `enviar`, tope `base.red.acciones_por_segundo`.
- `Textos.limpiar/seVe/exigir`.
- `ConfigServidor.definirBool/definirEntero/definirTexto` + `bool/entero/texto`: claves sueltas al estilo de Nova 3
  (`movil.fotos.max_kb`) en el mismo `miscelanea-server.toml`; cada sistema las define en su `XxxConfig.definir(b)`.
- GameTests en `src/gametest` (`@GameTestHolder("miscelanea")`, plantilla `miscelanea:vacia`, `./gradlew runGameTestServer`)
  y prueba en el juego `client/prueba/PruebaCI` + `Pasos`; CI `.github/workflows/nova.yml` (sin Release; jar y capturas
  en `prueba-<rama>`).

### Preguntas para el dueño
- **P1.** ¿Se pierden los números de teléfono (en Nova 3 no hay: se llama desde la agenda)? Propuesta: sí.
- **P2.** ¿Notas de voz en los chats y sonido en los vídeos, como en Miscelánea? Propuesta: sí, en `nova-movil-3`.
- **P3.** ¿Se mantienen los filtros de la cámara y el flash que deslumbra? Propuesta: sí, si Nova 3 no tiene algo igual.
- **P4.** ¿El servidor tiene **OmegaChips**? Si sí, el saldo viejo está en chips y el banco nuevo tiene que seguir
  usando chips (si no, un saldo de 729 chips de diamante pasaría a 729 esmeraldas). Propuesta: el banco nuevo usa el
  mismo `Dinero` que el viejo (OmegaChips si está, esmeraldas si no).
- **P5.** ¿Se mantiene «enviar un objeto» desde el banco? Propuesta: sí, como acción del banco nuevo.
- **P6.** ¿Tonos de llamada (general y por contacto) y modo silencio? Propuesta: el general y el silencio sí (Ajustes),
  por contacto no.
- **P7.** ¿Caras de CPM o cabezas de la piel en agenda y llamadas? Propuesta: CPM si está instalado, piel si no.
- **P8.** Gigante/enano: ¿se sigue usando Pehkui/CPM en el servidor? Si sí, hay que probar que no se pisan.
- **P9.** Miedo es «solo admins» en Nova 3 y en Miscelánea sale del destilador del laboratorio (y de la granada, el
  dardo y el gas). ¿Cuál vale? Propuesta: como en Miscelánea (se fabrica); lo demás, de Nova 3.
- **P10.** Sedante: ¿el de Nova 3 (lento; el fuerte duerme) sustituye a la jeringa/sedado de Miscelánea, o conviven
  (jeringa = sedado, poción = sedante nuevo)? Propuesta: conviven.
- **P11.** Estática: ¿se queda la de Miscelánea (con poderes) y no se trae la de Nova 3? Propuesta: sí.
- **P12.** ¿Qué objetos de Miscelánea no se pueden coger con el creativo limitado de un rango?
- **P13.** El banco y los datos nuevos van en archivos nuevos (`miscelanea_banco_nova.dat`…) y los viejos se quedan
  para siempre: ¿se borran a mano pasado un tiempo, o se dejan?

## Respuestas del dueño (2026-12-08) y decisiones
- **P4 OmegaChips: sí.** El banco nuevo cuenta en chips (1 chip = 1 moneda de cobre) cuando OmegaChips está y en esmeraldas si no, igual que `movil/Dinero`. El saldo viejo se importa en las mismas unidades, sin conversión.
- **Se conservan en el móvil nuevo** (P2, P3, P5, P6): notas de voz en los chats y sonido en los vídeos; filtros de la cámara y flash que deslumbra; tono general y por contacto y modo silencio; enviar un objeto desde el banco.
- **P9, P10, P11 Pociones:** miedo, sedante y estática se quedan **las de Miscelánea** tal cual. Las de Nova 3 con esos nombres **no** se traen. Del resto de las tandas 1 y 3 se trae todo, sustituyendo a las de Miscelánea con el mismo nombre.
- **P8 Pehkui y CPM: los dos se usan en el servidor.**
  - Gigante y enano usan la escala de Pehkui cuando está (API `compileOnly`, sin dependencia obligatoria) y los mixins propios de Nova 3 cuando no. Nunca las dos a la vez.
  - Las caras de CPM se mantienen en la agenda y las llamadas.
- **P1 (decisión mía):** se quitan los números de teléfono. La agenda es automática, como en Nova 3.
- **P7 (decisión mía):** caras de CPM cuando el jugador tiene modelo; si no, la cabeza de su piel.
- **P12 (decisión mía):** el creativo limitado de los rangos no deja ningún objeto de Miscelánea fuera por defecto. El op elige pestañas u objetos sueltos, como en Nova 3.
- **P13 (decisión mía):** los archivos viejos del móvil se dejan en disco. Cuando todo funcione, se dice en el README cómo borrarlos a mano.

## Lo que deja `nova-movil-1` (para `nova-movil-2` y `nova-movil-3`)
Hecho: la base de apps de Nova 3 (`movil.Apps`, `movil.red.MovilRed` sobre `base.Canal` «movil», `movil.datos.DatosMovil`
en `miscelanea_movil_nova.dat`, `client.movil.MovilScreen`/`Vista`/`AppsCliente`/`ui.Ui`), agenda y chats
(`miscelanea_chats_nova.dat`), banco y cajero (`banco.*`, `miscelanea_banco_nova.dat`, canal «cajero»), reloj, ajustes
(fondo, tono general y por contacto, silencio) y linterna (`LuzBlock` «luz_linterna»). Caras de CPM rehechas
(`movil.Caras` + `client.movil.CarasCliente`: se piden una a una, nunca todas al entrar).

**Lo viejo que queda enchufado** (`movil.viejo` y `client.movil.viejo`, se borra al sustituirlo):
- `AppsViejas` (común) + `PuenteViejo` (cliente): llamadas (2), cámara (6), fotos (7), Minegram (8), mapa (9) y cámaras de
  vigilancia (30) salen en el inicio nuevo con los ids que usarán al rehacerse; al tocarlas se abre la pantalla vieja
  (`viejo.MovilScreen(vista)`), y su «inicio» vuelve al móvil nuevo. La rama que rehaga una app quita su línea de los dos.
- Ficha de contacto (`VistaContacto.registrarBoton`): llamar, videollamada, ubicación y Minegram los pone `PuenteViejo`.
  Cabecera de los chats entre dos (`VistaChat.registrarBotonPrivado`): llamar. Con una llamada en marcha, el móvil se abre
  en ella (`MovilCliente.desvio`). La pose de mirar el móvil (`AnimMovil`, `MovilManoLayer`) sigue siendo la vieja,
  enganchada con `MovilCliente.mientrasAbierto/alCerrar`.
- El canal viejo (`viejo.MovilRed`, `viejo.MovilServidor`) solo atiende ya fotos, clips, llamadas, Minegram, ubicación,
  pose y flash. Su `S_SYNC` manda 0 chats y el tono/silencio/fondo/alarma de los Ajustes nuevos (`Ajustes.alCambiar`
  lo reenvía); `Llamadas.timbre` usa el tono de `Ajustes` (el del contacto si lo tiene). El flash pone la luz con
  `Linterna.destello` y deslumbra como antes.
- **Desactivado hasta `nova-movil-3`:** las notas de voz (iban en los chats viejos; `C_VOZ_TROZO` se ignora), la llamada de
  grupo desde un chat (pedía el id de un chat viejo), «ocultar siempre mi número» (estaba en los Ajustes viejos; el #31#
  del teclado sigue) y los números de teléfono (el teclado del Teléfono viejo aún llama por número: P1 dice quitarlos al
  rehacer las llamadas).
- **Desactivado hasta `nova-movil-2`:** mandar una foto o un vídeo de la galería a un chat (avisa «vuelve en la próxima
  versión»). Los chats nuevos ya enseñan un adjunto cualquiera como texto («Foto», «Vídeo», «Nota de voz»): las fotos
  nuevas solo tienen que ponerle `tipo=foto` y dibujarlo en `VistaChat`.
- Los chats viejos siguen dentro de `miscelanea_movil.dat` (la clase `viejo.MovilDatos` los lee y los vuelve a escribir
  igual); no se importan.
- La prueba en el juego vieja está en `client/prueba/PruebaVieja.java` (`-Dmiscelanea.prueba=true`), sin los pasos del
  inicio y de los Ajustes viejos; sus pasos de cámara, galería y llamadas siguen ahí. Para poder sacarla del paquete, lo
  de `client.movil.viejo` es todo `public`.

### Arreglos de la revisión de `nova-movil-1` (decisiones)
- **Canal viejo** (`viejo.MovilServidor.seAtiende`): cada paquete tiene su app (`APP_DE`); no se atiende sin móvil, con el
  móvil bloqueado o retenido, ni con su app apagada. Se atienden siempre colgar, dejar de compartir la ubicación, dejar la
  pose y pedir la foto de un marco (los marcos se ven sin móvil). Minegram tiene un solo interruptor (`movil.minegram.activa`).
- **Configuración vieja** (`movil.ConfigViejaMovil` + `mixin.ServidorConfigViejaMixin` al empezar `MinecraftServer.runServer`,
  antes de que Forge corrija el archivo): copia `miscelanea-server.toml.movil-viejo`, se trae solo lo que el admin había
  cambiado (lo que está como venía de fábrica en 1.3.2 se deja con el valor nuevo de fábrica) y marca `.movil-viejo.traido`.
- **Dinero:** una pieza es dinero salvo que tenga nombre de yunque o esté encantada; otros datos no cambian su valor (no se ha
  podido ver el jar de OmegaChips: es de código cerrado y no hay red a Modrinth desde la nube).
- **Grupos:** quien entra lee el historial de antes de entrar (decisión, `DatosChats.meter`).
- `ConfigServidor.fijar` solo con la marca de pruebas (`forge.enabledGameTestNamespaces` con `miscelanea`).

## Hecho en `nova-pociones`
- Paquetes `com.miscelanea.pociones` (común) y `com.miscelanea.client.pociones` (cliente). Lo que tiene evento de
  Forge va por eventos (`PocionesEventos`); el resto, por mixins sin MixinExtras (Miscelánea no lo lleva: `@Inject`,
  `@ModifyArg` y `@ModifyVariable`; ningún `@Redirect` nuevo: lo que suelta un jugador al morir se marca con
  `LivingDropsEvent` a `LOWEST` y la cadena de shaders rota se cierra con un `@Inject` en el `catch` de `PostChain.load`).
- **Ids:** se conservan los de Miscelánea (efectos y botellas `_largo`, `long_`/`strong_` de cupido y enemigo,
  `fantasma`, `fantasma_largo`, `mareo`); las botellas nuevas, `_largo`/`_fuerte`. No hace falta `MissingMappingsEvent`.
- **Borrado** lo que se sustituye: `effect/` (cupido y enemigo), el viejo `pociones/` y `client/pociones/` (estado por
  paquete, niebla con sirena, reventón con sangre, viñeta), el fantasma de `tortura/efectos` (efecto, paquete y cliente),
  el efecto de controles de `bromas` (la broma sigue y lanza el nuevo), la poción de mareo con náusea de `ModPotions`
  (el destilador da la nueva) y los sonidos `pociones_berserk`, `pociones_reventar` y `pociones_sirena`. El ojo de la
  ecolocalización vieja con Simple Voice Chat se conserva (`EcoCliente.habla/hablaYo/hablando/yoHablando`: lo usan el
  plugin de voz y las llamadas del móvil viejo).
- **Pehkui** (`maven.modrinth:pehkui:3.8.2+1.20.1-forge`, `compileOnly` + `runtimeOnly` solo para las pruebas): con él,
  una escala propia `miscelanea:pocion` que multiplica `pehkui:width` y `pehkui:height`; sin él, los mixins de Nova 3.
  `Tamanos.modo()`; nunca los dos (GameTest `nuncaLasDosEscalasALaVez`). El modo **se fija al arrancar el servidor**
  (`ServerAboutToStartEvent`; cambiar `usar_pehkui` en marcha no hace nada hasta reiniciar) y va en el estado de cada
  criatura con tamaño (bit 30 de `ESTADO`): el cliente usa ese y no el suyo. La escala de Pehkui se vuelve a poner al
  clonar, al entrar y al cambiar de dimensión, y se corrige cada segundo. Las GameTests de tamaño se pasan en los dos
  modos (las `...Propio` fuerzan los mixins) y la prueba en el juego va dos veces (`nova.yml`: sin Pehkui en
  `prueba-<rama>` y con Pehkui en el cliente en `prueba-<rama>-pehkui`).
- **Revisión** (arreglos y lo que el dueño quiere conservar de Miscelánea): alcance = el de siempre + lo que suben los
  ojos (el servidor de Forge 47 valida con `canReach(pos, 1.5)` y `canReach(criatura, 3.0)` desde los ojos), con
  tope 10/8; gigante hasta ×4 (nivel III) con +25 %/+35 % de velocidad; niebla viviente de Miscelánea (dañina, sirena,
  ceniza, grano, contagio a 12 bloques solo con PvP y sin vanish); sed de sangre con viñeta roja, golpe de música y 50 a
  puño (topes contra jugadores a `LOWEST`); fantasma con tinte azulado; espejismo también en la puntuación de debajo del
  nombre; el laboratorio sin pociones de admin (suero 3 y tanque: mareo); dentro de un aparato no cambia el tamaño; se
  limpian una vez las claves viejas de `getPersistentData`.
- **Ganchos para `nova-panel-1`** (hasta entonces: nadie en vanish; admin = op 2):
  - `Pociones.enVanish` y `Pociones.esAdmin` (servidor): vanish no cuenta para cupido, enemigo ni pisotón, ni se
    disfraza ni nadie se disfraza de él; nadie se disfraza de un admin.
  - `Pociones.vetadaEnCreativo(ItemStack)`: el creativo limitado de los rangos tiene que llamarla. Veta las botellas,
    arrojadizas, persistentes y flechas de las «solo admins», los efectos sueltos y el estofado sospechoso con esos efectos.
  - `VistaPociones.veVanish` y `VistaPociones.ocultaPorVanish` (cliente): quien ve el vanish ve los nombres del fantasma
    y el camaleón; la térmica y las huellas no revelan a quien está en vanish.

## Junta 1 (`nova-junta-1`): `nova-movil-1` + `nova-panel-1` + `nova-pociones`
Sale de `nova-movil-1` y se fusionan (merge, sin rebase) `nova-panel-1` y `nova-pociones`.

**Choques y cómo se han juntado:**
- **Móvil viejo:** el panel tocaba `movil.Banco`, `movil.Llamadas` y `movil.MovilServidor` (su `alcanzable` con el vanish);
  `nova-movil-1` ya los había movido a `movil.viejo` (y borrado el banco viejo) con el vanish por los ganchos de la agenda.
  Se queda la versión del móvil; `RevisionPanelPruebas.movilVeDesconectadoAlDelVanish` prueba ahora `viejo.Llamadas.alcanzable`
  con los ganchos de verdad (en el móvil viejo el vanish es «desconectado» para todos, también para otro admin).
- **`ConfigServidor`:** queda un solo `fijar` (el de `nova-movil-1`: en memoria, en `FIJADAS`, solo con la marca de pruebas
  `forge.enabledGameTestNamespaces`). El de `nova-pociones` (que escribía el archivo con `set`) se quita y `PocionesComun.conClave`
  usa el de la base (al acabar, `fijar(clave, null)`). `ConfigDePrueba` del panel (que tocaba `cachedValue` por reflexión) pasa
  a ser una capa fina sobre `ConfigServidor.fijar` (nuevo `ConfigServidor.deFabrica` para saber el tipo). Las claves se definen
  las tres: `Movil.definirClaves`, `PanelConfig.definir`, `Pociones.definirClaves`. `PasosPanel.fijar` sigue con `cachedValue`:
  en la prueba en el juego no está la marca de pruebas.
- **`miscelanea.mixins.json`, `Pasos`, idiomas, CHANGELOG, README y este diseño:** se juntan las partes (los idiomas, sin
  claves repetidas con valores distintos). Capturas: móvil 100–139, panel 200–299, pociones 300–344, junta 400–419.
- **`EcoCliente`:** el de `nova-pociones` (rehecho); el móvil solo le había cambiado el paquete de `MovilCaptura`, que el nuevo
  ya no usa. **`LaberintoBlockEntity`:** `Competicion.sinContar` del panel alrededor del `teleportTo` y el efecto de enano de
  las pociones nuevas.
- **Mixins sobre lo mismo:** `PlayerRenderer.renderNameTag` lo tocan el vanish (`NombreSobreCabezaMixin`, cancela en `HEAD`)
  y el espejismo (`EspejismoPuntuacionMixin`, apunta en `HEAD` y cambia un argumento): se llevan bien en cualquier orden.
  `ServerGamePacketListenerImpl`, `MinecraftServer` y `PlayerList` tienen dos mixins cada uno, en métodos distintos.
  `LivingEntityMixin` es el de antes con los cambios de las pociones (no lo toca el panel).

**Enchufado** (`com.miscelanea.Enchufes`, al preparar el mod, y `client.EnchufesCliente`), cada cosa con su GameTest
(`JuntaPruebas`, `CompeticionPruebas.dineroAlBancoDeVerdad` y `crecerNoEsTeletransporte`):
- `Premio.banco` → `Banco.mover(..., autor)`: solo un op, con tope por puesto y diario (lo mira el panel), apuntado con su autor.
- Vanish ↔ móvil, con las reglas de Nova 3: `Chats.permisoAbrir.and(Vanish::dejaAbrirChat)`,
  `Agenda.verConectado.and(no está en vanish o puede verle)`, `Agenda.comoDesconectado.or(Vanish.esta)`.
- Vanish ↔ pociones: `Pociones.enVanish.or(Vanish.esta)`, `Pociones.esAdmin` = op o un rango con alguna sección;
  `VistaPociones.veVanish` = `Etiquetas.clienteVeVanish`, `ocultaPorVanish` = jugador en `Etiquetas.CLIENTE_VANISH` para quien no lo ve.
- `Creativo.vetar(Pociones::vetadaEnCreativo)`; fuera la lista doble de `Creativo` (`EFECTOS_DE_ADMIN`/`pocionVetada`):
  ahora también espejismo, camaleón y visión térmica.
- Gancho de más: el sitio libre al que lleva crecer con la de gigante (`Tamanos.mover`) va dentro de `Competicion.sinContar`.
- `PanelRed.bloquear` no tiene aún quien lo use (los congelados son de `nova-panel-2`).

## Hecho en `nova-panel-2` (moderación, sección Móvil y reportes)
Sale de `nova-junta-1` y fusiona (merge) `nova-movil-2`: choques solo de añadir (CHANGELOG, `Pasos.definir`, idiomas y
mixins), juntados. Se enchufa en `Enchufes` (`Moderacion.registrar()` y luego `Reportes.registrar()`) y en
`EnchufesCliente` (`ModeracionCliente`, `ReportesCliente`, que registra la app Ayuda). Claves en `PanelConfig`
(`panel.moderar/moviles/reportes.activa`, `[moderacion]`, `[reportes]`) y la app en `Movil.cargarApps` (`movil.ayuda.activa`).
Datos en `data/miscelanea_moderacion.dat` y `data/miscelanea_reportes.dat`, los dos sobre `base.DatosGuardados`.
Capturas: moderación 500–530, reportes 540–562.

**Lo de Nova 3, igual:** buscar, congelar (`CongelarMixin` en `ServerGamePacketListenerImpl`, sin MixinExtras), silenciar,
inventario de solo lectura (`MenuSoloLectura`), quitar objetos (solo op, `guardar` sin `Inventory.add`), ir y traer,
historial, lecturas en su propia cola, banco con motivo/tope/nunca a uno mismo, fotos y vídeos (`ver_video`), Minegram,
quitar el móvil (linterna, ubicación, selfie, subidas, bajadas, vídeos en cola y la grabación del cliente), reportes con
foto o vídeo, avisos con tope global, foto conservada hasta cerrar, «atender» con confirmación y `/ayuda` + `/reportes`.

**Cambios por ser Forge:** comandos por `CommandEvent`, chat por `ServerChatEvent`, portales por
`EntityTravelToDimensionEvent` (en vez de `ComandosMixin`, `ServerMessageEvents` y `CongelarJugadorMixin`).
`Canal.bloqueadoPuedePedir` (lo pone `PanelRed`): a un admin congelado se le atienden solo las acciones `pedir_*`.

**Lo propio de Miscelánea:**
- `base.FiltroRed`: todos los paquetes del mod que llegan de un cliente (los de `ModNetwork` y de los canales de cada
  sistema, menos `CanalPacket` y el canal viejo del móvil) pasan por `FiltroRed.filtrar`: a un congelado no se le atiende
  ninguno (armas, ganchos, ocarina, Llave Espada, Estática, juegos, aparatos...).
- `CongelarMovimientoMixin` (`ServerPlayer.teleportTo(DDD)`, `teleportTo(ServerLevel,...,FF)`, `teleportRelative`): nada
  del servidor mueve a un congelado (pista de baile, laberinto, perlas) salvo `Moderacion.moverComoAdmin` (ir, traer).
  El `/tp` de un admin usa la forma con movimientos relativos y sigue funcionando.
- Un congelado no se sube a nada (`EntityMountEvent`); al congelarle se le baja con el sitio de bajada de cada atracción
  y, si queda en el aire, se le deja en el suelo de debajo.
- Teléfono viejo: `viejo.MovilServidor.puedeLlamar` (ni congelado ni silenciado) y `puedeContestar` (silenciado no);
  silenciar o quitar el móvil cuelga la llamada (`viejo.Llamadas.colgar`).
- Notas de voz: un op las escucha desde Móvil → Chats (`oir_nota`, apuntado como lectura una vez cada 10 min;
  `NotasVoz.mandarSinMirar`, `NotasVozCliente.alternarComo`).
- Historial de llamadas: `Moviles.historialLlamadas`, que por ahora lee el registro del teléfono viejo
  (`historialViejo`). **Gancho para `nova-movil-3`:** cambiarlo con una línea por el historial de las llamadas nuevas
  (mismo formato: `n`, `g`, `t`, `v`, `c`, `d`) y llamar a `Moderacion.apuntarLlamada` al acabar cada llamada (la cola
  de llamadas del registro ya existe).

### Arreglos de la revisión de `nova-panel-2` (decisiones)
Pruebas en `RevisionPanel2Pruebas` (primero en rojo, commit aparte).
- **Registro que no se inunda** (`DatosModeracion.apuntar(..., Topes)`): cuatro colas (poca monta, `SENSIBLES` + todo lo
  de un op, lecturas, llamadas), cada una con su tope; lo mismo (tipo + autor + objetivo + detalle) repetido en
  `moderacion.agrupar_segundos` (600) es una línea con `veces`/`desde` (va al final con número nuevo; al panel llega como
  «×N» en el detalle; en el registro del servidor salen la 1.ª, 2.ª, 3.ª, 4.ª, 8.ª, 16.ª…); una lectura repetida no se
  toca, y las de listas por páginas (`POR_PAGINAS`) no miran el detalle; `quitar_objeto` y `ajustar_saldo` nunca se
  agrupan; tope por autor y cola (`moderacion.por_autor_maximo`, 1000): se van las suyas. `Entrada` lleva además
  `porOp` (`op`) y `oculto`. Los `apuntar` de antes (con topes a mano) siguen para los datos tal cual. Atender un
  reporte que ya era suyo no se apunta. Lo ya guardado sin `op` se queda en la cola que le toque por su tipo.
- **El reportado no se venga:** `Moderacion.protegido` (gancho con `or`; los reportes ponen «tiene un reporte sin cerrar
  contra ese admin») entra en `puedeCastigar` y en `puedeQuitar` (borrar foto/publicación/comentario, saldo, quitar
  objeto, traer). Interruptor `reportes.proteger_denunciante` (por defecto sí). **Lo que cuesta:** el «no puedes» le deja
  intuir al reportado que ese jugador le ha reportado, y con un solo op un jugador se libra del panel reportándole (quedan
  `/ban`, `/kick`, la consola o apagar el interruptor). La foto de un reporte sin cerrar se conserva la borre quien la
  borre (`Fotos.borrarSalvoConservada` en `borrarPorModeracion` y `borrarTodasDe`).
- **Sin fugas al reportado:** las líneas de los reportes llevan `oculto = contra` y `Moderacion.puedeVerLinea` las quita
  del historial y de «Lecturas» de ese admin (va en la línea, no mirando el reporte, que puede haberse recortado).
- **`puedeCastigar`:** quien no es op no castiga a nadie con un rango con secciones (`Moderacion.esAdmin`; `Reportes.esAdmin`
  delega). **Op desconectado:** `PlayerList.isOp(new GameProfile(id, ""))` (la lista de op va por id), sin la caché de perfiles.
- **`CongelarMixin`:** también `handleSetCreativeModeSlot`, `handlePlaceRecipe`, `handleContainerButtonClick` y
  `handleRenameItem` (`@Inject` en `HEAD`, cancelable, `require` por defecto). `handleSetCarriedItem` no: cambiar de ranura
  de la barra no mueve ni usa nada y cortarlo desincroniza qué lleva en la mano.
- **Flecos:** el nombre de un objeto, a 64 letras; un rechazo por tope lleno, una línea por minuto en el registro del
  servidor; nadie atiende ni cierra su propio reporte (`es_tuyo`; la vista apaga «Atender» y no enseña la respuesta);
  `caducar` limpia `silencioPorOp`/`sinMovilPorOp` y el estado manda esas marcas solo si el castigo sigue vivo; `reabrir`
  respeta `reportes.abiertos_total` (`lleno`).
- **Mixins en la CI:** `teleportTo(DDD)V` y `teleportRelative(DDD)V` existen en `ServerPlayer` 1.20.1 (mirado en los
  mappings de Mojang). El trabajo «Arrancar un servidor» solo veía un mixin roto si su clase llegaba a cargarse sin
  jugadores; ahora arranca con `-Dmiscelanea.comprobar_mixins=true` y `base.MixinsAlArrancar` carga todas las clases a
  las que van los mixins del mod (se las deja dichas `ComprobarMixins.acceptTargets` en una propiedad del sistema).
- **Prueba en el juego:** el jugador ya no responde su propio reporte: responde el de Ana (548–549) y el suyo lo cierra
  Carla, otra admin de mentira (551).
- **Pendiente para la junta 2 (aviso de `nova-movil-3`):** las llamadas perdidas se guardan en el chat como un mensaje
  de texto vacío con adjunto `tipo=llamada` (+ `video`), y el texto lo pone cada cliente. Aquí ese tipo aún no existe:
  `VistaMoviles` (Móvil → Chats, el chat leído) solo conoce `foto`/vídeo y `voz`, así que al juntar hay que pintarle su
  renglón («llamada perdida» / «videollamada perdida», como hace `Chats.tipoEnResumen` en la lista) para que no salga un
  renglón vacío. El servidor no hay que tocarlo: `Moviles.leerChat` manda el mensaje tal cual.

## Lo que deja `nova-movil-3` (para `nova-panel-2`)
Hecho: la app Teléfono de Nova 3 (`movil.llamadas.*`: `Llamadas`, `Llamada`, `EstadoLlamada`, `Cara`, `Voz`, `Jpeg`,
`TopeBytes`; `client.movil.llamadas.*`) con todos los arreglos de su revisión (expulsar del grupo corta, vanish, spam,
HUD fuera del primer fotograma, canal atascado, fps y tamaño según el presupuesto). La voz va por el plugin de SVC que ya
había (`movil.voz.MovilVozPlugin`, que ahora consulta `llamadas.Voz`; `MovilVoz` se queda solo con el códec para notas de
voz, vídeos y la mesa de DJ).

- **Ganchos para la moderación** (`Llamadas`): `puedeUsar` (puede estar en una llamada; el repaso de cada segundo saca a
  quien deja de poder), `puedeLlamar` (puede EMPEZAR una; si no, `FIN_NO_PUEDES`), `permisoLlamar` (regla por pareja) y
  `apunte` (quién llamó a quién y cuánto duró). Además `puedeEstar` ya mira `MovilRed.CANAL.bloqueado` y `MovilRed.retenido`.
- **Se conserva de Miscelánea:** el tono por contacto y el modo silencio de Ajustes (`Llamadas.tonoPara`; suena con
  `playNotifySound`, solo para quien recibe), la cobertura (`movil.llamadas.sin_limite`/`distancia`/`entre_dimensiones`,
  de fábrica sin límite, `FIN_SIN_COBERTURA`), el interruptor de las videollamadas (`movil.llamadas.video`, el cliente lo
  sabe por `llamadas/config`), los logros `llamada`, `videollamada` y `sin_cobertura`, los botones de llamar y
  videollamada de la ficha de un contacto, el móvil que se abre en la llamada en marcha y las caras de CPM (avatar de la
  llamada y, en la videollamada delantera de alguien que no está cargado, la cara de su modelo en vez del maniquí).
- **La pose de mirar el móvil** pasa al canal nuevo: `movil.PoseMovil` (grupo `pose`, a quien ve al jugador) +
  `client.movil.PoseMovilCliente`, `AnimMovil` y `MovilManoLayer` (fuera de `viejo`).
- **Borrado:** `movil.viejo` y `client.movil.viejo` enteros (canal `miscelanea:movil`, `MovilServidor`, `AppsViejas`,
  `PuenteViejo`, `MovilDatos`, las llamadas viejas), `MovilConfig` (sus opciones pasan solas, ver `ConfigViejaMovil`) y
  `MovilViejoPruebas` (lo que no era del canal viejo sigue en `MovilAntesPruebas`). De `MovilCaptura` solo quedaba en uso
  `shaders`, `descargar` y `decodificar`: están en `client.base.ImagenesGl`. Las claves de idioma del móvil viejo se dejan.
- **Datos:** el registro de llamadas viejo (`perfiles[].llamadas`) se trae una vez al historial nuevo
  (`ImportarHistorial`, marca `general.llamadas.importado` en `miscelanea_movil_nova.dat`); el archivo viejo no se toca.
  La marca solo se pone si se ha leído entero (ver los arreglos de la revisión, abajo).
- **No se trae (pregunta al dueño):** el número oculto (#31#) y su logro `numero_oculto` (queda sin forma de conseguirse),
  la llamada en espera (en Nova da «ocupado») y el botón de manos libres (guardar el móvil ya deja la llamada en marcha).
  Los números y el teclado se fueron con P1.

### Arreglos de la revisión de `nova-movil-3` (decisiones)
- **Vanish entre dos** (`Llamadas.alcanzable`): además de `permitido`, quien llama tiene que ver conectado al otro
  (`Agenda.seVeConectado`), como en la de grupo. A un admin en vanish no le suena aunque ya hubiera chat: da «no
  disponible», igual que un desconectado. Él sí puede llamar. Las **caras** de una de grupo llevan el mismo filtro que el
  estado (`Llamadas.sabeDe`).
- **App apagada a mitad de llamada:** `puedeEstar` mira `Apps.activa("llamadas")` (con la app apagada el canal ya no atiende
  ni `colgar`), así que el repaso de cada segundo saca a todos con `FIN_CORTADA`. Con `movil.llamadas.video` apagado, el
  repaso apaga las cámaras y la llamada sigue con voz. A los clientes no se les vuelve a mandar `llamadas/config` ni la
  lista de apps al cambiar la configuración (eso sigue siendo solo al entrar, como en todas las apps).
- **Llamada perdida en el chat:** el servidor escribe el mensaje **sin texto**, solo con el adjunto `tipo=llamada` + `video`;
  lo dice el cliente (`ChatsCliente.llamadaPerdida`, claves `movil.miscelanea.adjunto.llamada` y `.videollamada`) en la
  burbuja, en el aviso y en la lista de chats (`Chats.tipoEnResumen` da `videollamada`). Pasa por `Chats.puedeEscribir` de
  quien llamó (si ya no está conectado, vale lo que podía al empezar la llamada: `Llamada.podiaEscribir`). La moderación
  (`nova-panel-2`) verá esos mensajes con el texto vacío: que los pinte por su adjunto.
- **Caras:** el casco (con `SkullOwner`) ya no va cada 5 tics: `Cara.casco` es null si no viene, y solo viene cuando cambia
  o para quien aún no lo tiene (`Llamada.Miembro.casco` y `cascoVisto`); el cliente se queda con el último.
- **Menores:** `micro` y `camara` no avisan si no cambia nada (y devuelven true); `micro` pide estar dentro (no sonando);
  la acción `estado` (ningún cliente la usa aún) solo contesta si lo que vería ha cambiado (`EstadoLlamada.sinReloj`); un
  `llamar`/`llamar_grupo` que no tiene sentido (a uno mismo, a un grupo que no es suyo) contesta `FIN_NO_PUEDES`, y si ya
  estaba en una llamada se le vuelve a mandar su estado (un fin le cerraría la suya). Lo que el canal ni entrega (app
  apagada, sin móvil, tope por segundo) sigue sin respuesta: el cliente deja de esperar a los 5 s.
- **`ConexionJuegoAccessor` fuera:** `ServerGamePacketListenerImpl.connection` es privado en 1.20.1, pero Forge lo abre con
  su access transformer (`f_9742_`, lo usa `NetworkHooks`), así que `j.connection.connection` compila sin AT propio.
  `CanalAccessor` se queda (Forge tiene `Connection.channel()`; se puede cambiar cuando se quiera).
- **`ImportarHistorial`:** la marca `importado` solo se pone si el archivo se leyó entero y se trajo lo de todos. Si no,
  queda `general.llamadas.importando` (`intentos`, `proximo`, `perfiles`) y se reintenta pasado un minuto, hasta 3 veces;
  a la tercera se deja con `importado.roto`. Cada jugador es todo o nada (su historial se arma entero antes de guardarlo)
  y el reintento no toca a quien ya lo tiene. `ImportarAjustes` sigue marcando a la primera (no se pidió cambiarlo).

## Junta 2 (`nova-junta-2`): `nova-panel-2` + `nova-movil-2` (lo último) + `nova-movil-3`
Sale de `nova-panel-2` (que ya lleva la junta 1 y un `nova-movil-2` de antes de su revisión) y fusiona (merge, sin
rebase) primero `nova-movil-2` y luego `nova-movil-3`. Ojo: `nova-movil-3` no sale de lo último de `nova-movil-2`, sino
del mismo commit que `nova-panel-2` (`d2153bc`), así que los arreglos de la revisión del móvil 2 solo están aquí juntos
con las llamadas.

**Choques y cómo se han juntado:**
- **`nova-movil-2`:** solo de añadir. CHANGELOG (la línea «Para los admins» del móvil 2, la nueva; debajo, el panel 2),
  README (la fila de Ayuda del panel 2 + la de Ajustes nueva) e idiomas (lo de los dos; ninguna clave con dos valores).
- **`movil.viejo` y `client.movil.viejo`:** borrados, como en `nova-movil-3`. `nova-panel-2` solo había tocado
  `viejo.MovilServidor` (`puedeLlamar`/`puedeContestar` en `seAtiende`): no se resucita; eso pasa a los ganchos de
  `llamadas.Llamadas` (abajo). `Moviles.historialViejo`/`historialLlamadas` y `Moviles.HISTORIAL_LLAMADAS_MAX` se quitan
  (ahora `Llamadas.historial` y `Llamadas.HISTORIAL_MAX`); `Moviles.LLAMADA_*` son los tipos de `Llamadas`.
- **`Movil.cargarApps`:** `..., AppCamaras.APP, Llamadas.APP, Reportes.APP`; fuera `AppsViejas.cargar()`.
- **`miscelanea.mixins.json`:** los del panel, pociones y moderación + `ConexionJuegoAccessor` y `CanalAccessor`.
- **`EcoCliente`:** el de `nova-pociones` (el móvil 3 solo cambiaba `MovilCaptura.shaders` por `ImagenesGl.shaders`, y el
  rehecho ya no lo usa). **`PruebaVieja`:** la comprobación del eco de pociones (`entesVistos`) con `ImagenesGl.shaders`.
- **`MovilAntesPruebas.configuracionViejaSeTrae`:** espera las dos cosas (`Videos.POR_JUGADOR` = 0 del móvil 2 y las
  tres claves de las llamadas).
- **`Pasos.definir`:** móvil, panel, pociones, junta 1, fotos, **llamadas**, moderación, reportes y junta 2. Capturas:
  llamadas 180–191, moderación 500–530, reportes 540–562, junta 2 570–571 (ningún número repetido).
- **CHANGELOG, README y este diseño:** una sección por cosa (móvil 3 antes que panel 2); el historial de llamadas del
  panel ya no habla del teléfono de antes.
- **Pruebas:** `ModeracionMiscelaneaPruebas.telefonoViejo` e `historialDeLlamadasViejo` se quitan (probaban el canal
  viejo); lo mismo, sobre las llamadas nuevas, está en `Junta2Pruebas`. `RevisionPanelPruebas.movilVeDesconectadoAlDelVanish`
  prueba ahora `llamadas.Llamadas.alcanzable` con la regla de Nova 3 (otro admin sí puede llamar a quien está en vanish).

**Enchufado** (en `Moderacion.registrar`, como en Nova 3), con sus GameTests en `Junta2Pruebas`:
- `Llamadas.puedeUsar.and(ni silenciado ni sin móvil)`: ni llaman ni cogen, a quien les llama le sale «No disponible»
  y se les corta la que tuvieran (`Moderar.silenciar` y `Moviles.apagarSuMovil` llaman a `Llamadas.revisar`, sin esperar
  al repaso de cada segundo).
- `Llamadas.puedeLlamar.and(ni congelado ni silenciado, con aviso)`: el congelado sigue en la suya y coge, pero no
  empieza ninguna (`FIN_NO_PUEDES` + `moderar.miscelanea.congelado.llamar`).
- `Llamadas.apunte = Moderacion::apuntarLlamada`: cada llamada a la cola de llamadas del registro (`moderacion.llamadas_maximo`).
- Móvil → Llamadas del panel lee `Llamadas.historial` (el registro de antes ya lo trae `ImportarHistorial` una vez).
- El vanish no necesita nada nuevo: `Llamadas.permitido` usa `Chats.permisoAbrir` y la agenda, que ya enchufó la junta 1.
- Prueba en el juego: `PasosJunta2` (570 `moviles_llamadas`, 571 `moviles_lecturas_llamadas`).

**Arreglo de paso (es de `nova-panel-2`):** `VistaMoviles.iniciarFotos` guardaba en cada fila un `subList` de
`ModeracionCliente.FOTOS`; si llegaba otra página antes de rehacer la lista, el juego se cerraba al dibujar
(`ConcurrentModificationException`, visto en el paso 522 de la prueba en el juego). Ahora cada fila guarda una copia.

**Segunda fusión de `nova-movil-3`** (sus arreglos de revisión, `dcf2559..62e8e65`): choques en CHANGELOG (su línea de
arreglos va con el móvil 3, antes del panel 2), en este diseño (su apartado, antes de este) y en `miscelanea.mixins.json`
(fuera `ConexionJuegoAccessor`, se queda `CanalAccessor` al final). Lo que pedía a la moderación: Móvil → Chats pinta la
llamada perdida por su adjunto (`tipo=llamada` + `video`, con `ChatsCliente.llamadaPerdida`), porque ya va sin texto.

**Segunda fusión de `nova-panel-2`** (sus arreglos de revisión, hasta `3717e9f`): choques en CHANGELOG (se quedan
«Moderación y llamadas» de la junta y sus reglas nuevas) y en este diseño (su apartado de decisiones, antes de lo del
móvil 3). `base.MixinsAlArrancar` y el refuerzo de «Arrancar un servidor» en `nova.yml` entran tal cual; lo del teléfono
en `Moderacion`, `Moderar` y `Moviles` se fusionó solo sobre los ganchos nuevos.

**Prueba frágil arreglada:** `ChatsPruebas.agendaRecuerdaDesconectados` fallaba solo en la junta: la agenda tiene tope
(400, los conectados primero) y con los jugadores de mentira de todas las pruebas juntas el desconectado ya no cabía.
Ahora, mientras dura, solo cuentan como conectados los suyos (`Agenda.verConectado`).

**Para volver a fusionar** `nova-movil-3` o `nova-panel-2` cuando cambien: los choques volverán a salir en los mismos
sitios. Lo que `nova-panel-2` toque del teléfono viejo (`viejo.*`, `historialViejo`, `telefonoViejo`) aquí no existe:
se pasa a `Llamadas` como arriba.

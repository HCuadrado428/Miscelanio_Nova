# Miscelánea

**Un mod de Forge para Minecraft 1.20.1 que junta en uno solo una sala recreativa, una feria, juegos de mesa, un móvil con apps, armas sacadas de videojuegos, pociones raras, bromas entre amigos y un hombre de estática.** Está hecho para servidores de amigos y rol: casi todo se juega con otras personas.

| | |
|---|---|
| **Minecraft** | Java 1.20.1 |
| **Cargador** | Forge 47.x |
| **Lado** | Cliente **y** servidor (los dos necesitan el mod) |
| **Idiomas** | Español e inglés |
| **Arte** | Pixel art a 32×32 (2 texeles por píxel del modelo), sonidos generados por código |

---

## Índice

1. [Instalación](#instalación)
2. [Primeros pasos](#primeros-pasos)
3. [El móvil](#el-móvil)
4. [Banco, Bizum y cajero](#banco-bizum-y-cajero)
5. [Sala recreativa](#sala-recreativa)
6. [Feria](#feria)
7. [Juegos de mesa y mesas](#juegos-de-mesa-y-mesas)
8. [Pista de baile](#pista-de-baile)
9. [Armas y equipo](#armas-y-equipo)
10. [El hombre de estática](#el-hombre-de-estática)
11. [Pociones y efectos](#pociones-y-efectos)
12. [Bromas](#bromas)
13. [Sala de juegos](#sala-de-juegos)
14. [Rave, discoteca y concierto](#rave-discoteca-y-concierto)
15. [Colección, pesca y tesoros](#colección-pesca-y-tesoros)
16. [Casa, cocina y movimiento](#casa-cocina-y-movimiento)
17. [Panel de admins](#panel-de-admins)
18. [Comandos](#comandos)
19. [Configuración](#configuración)
20. [Compatibilidad con otros mods](#compatibilidad-con-otros-mods)
21. [Compilar desde el código](#compilar-desde-el-código)

---

## Instalación

1. Instala **Minecraft Java 1.20.1** con **Forge 47.x**.
2. Descarga el `.jar` de Miscelánea desde [Releases](https://github.com/HCuadrado428/Miscelanio_Nova/releases) y ponlo en la carpeta `mods`.
3. Añade las dependencias obligatorias:
   - **GeckoLib** (Forge 1.20.1)
   - **playerAnimator** (Forge 1.20.1)
4. En un servidor, el mod y las dependencias van **en el servidor y en todos los clientes**, siempre en la misma versión. Si las versiones no coinciden, el juego no deja entrar.

**Opcionales** (el mod funciona sin ellos y, si están, se integra con ellos):

| Mod | Para qué |
|---|---|
| **Simple Voice Chat** (2.5.0 o más) | Llamadas y videollamadas, notas de voz, imitar voces de la estática y voces con efecto |
| **Customizable Player Models** | Las texturas de la estática y las heridas se adaptan a cada modelo |
| **bendy-lib** (4.0.x) | Codos y rodillas que se doblan en las animaciones |
| **OmegaChips** | El banco usa sus monedas en vez de esmeraldas |
| **JEI** | Consultar recetas |
| **Incapacitated** | La sala de juegos respeta el estado de "incapacitado" |
| **WaterFrames** | Sus teles, cuadros y proyectores cuentan como pantallas para la estática |
| **SecurityCraft** | La estática viaja por las cámaras de seguridad y sale en los monitores |

---

## Primeros pasos

- Todo el contenido está en **9 pestañas del creativo**: Feria y atracciones, Sala recreativa, Juegos de mesa, Armas y combate, Sala de juegos, Pociones y efectos, Bromas, Peluches y Varios.
- **Teclas con preferencia:** mientras usas un arma o poder del mod, sus teclas solo hacen lo suyo aunque otro mod use la misma tecla (por ejemplo, R para recargar la ballesta no recarga los sombreadores, y V para fijar objetivo con la Llave Espada o el Hacha Leviatán no abre el chat de voz). Las teclas de Minecraft y la rueda del ratón siguen funcionando. Fuera de ese momento, la tecla es de todos.
- **Bloques solo de creativo** (las máquinas, atracciones y aparatos que no tienen receta): en supervivencia son **irrompibles**, ni se pican ni los vuela una explosión. En creativo se quitan normal. La lista es la etiqueta `miscelanea:solo_creativo`.
- Las teclas propias están en **Opciones → Controles → Miscelánea** y se pueden cambiar todas. Si algo no responde, mira que su tecla no choque con otra.
- Cada objeto explica en su descripción cómo se usa.
- Los marcadores de récords y los rankings se guardan en el servidor. Usa `/miscelanea ranking` para verlos.

---

## El móvil

Un smartphone de verdad dentro del juego. Se abre con **clic derecho** o con su tecla (**B** por defecto) y la carcasa se tiñe con tintes.

| App | Qué hace |
|---|---|
| **Chats** | Mensajes entre dos y de grupo (hasta 16 personas por grupo; quien lo crea añade y quita gente, cualquiera se sale; si sale quien lo creó, el grupo pasa al que más tiempo lleva en él; quien entra en un grupo ve los mensajes de antes). Los mensajes llegan aunque el otro esté desconectado y los ve al volver; si alguien no lleva el móvil encima, su chat se pone en gris hasta que lo recupera. Con el móvil guardado, un mensaje nuevo sale en un aviso arriba de la pantalla |
| **Teléfono** | Llamadas y videollamadas, entre dos o con un grupo de chat (hasta 6), a cualquier distancia y dimensión (salvo que el servidor ponga un límite). La voz va por Simple Voice Chat (sin él, la llamada funciona pero no se oye, y se avisa). Dos pestañas: **Recientes** (perdidas en rojo, hechas y recibidas, con lo que duraron; tocar una la devuelve) y **Contactos**. Si te llaman con el móvil guardado sale un cartel arriba: la **O** coge o cuelga y **Mayús+O** rechaza (se cambia en Controles). Sin respuesta en 30 s queda como **perdida** (con un número sobre el icono y, si tenéis chat, «Llamada perdida» en él); si la otra persona ya está hablando, **ocupado**. Micro silenciable. **Videollamada:** con la cámara de delante se te ve a ti (tu piel o tu modelo de Customizable Player Models, con lo que lleves en la cabeza y el color de tu cielo, sin mandar vídeo); con la de atrás se manda vídeo de verdad de lo que ves. Suena el tono que tengas puesto para quien llama (o el general) y, en modo silencio, solo vibra; solo lo oyes tú. También se llama desde la ficha de un contacto o desde la cabecera de un chat (entre dos o de grupo) |
| **Agenda** | Salen solos los jugadores que llevan un móvil encima (o lo llevaban al salir del servidor), primero los conectados. Tocando a alguien se abre su ficha: escribirle, llamarle, videollamada, un Bizum, compartirle tu ubicación, su Minegram y **su tono de llamada** |
| **Cámara y galería** | Fotos con zoom (rueda, hasta x4), filtros (blanco y negro, sepia, antigua, viva, visión nocturna, 8 bits, Game Boy, térmica…) y flash (tecla F: apagado, encendido o automático; ilumina el sitio y, al hacer la foto o empezar un vídeo, deslumbra a quien esté delante mirándote, como mucho una vez cada 3 s y nunca con el PvP apagado). Con un filtro puesto, el visor ya enseña cómo va a salir. Selfie con la mano o con el **palo selfie** (R y P). Vídeos de hasta 15 s (V), con sonido si hay Simple Voice Chat, tienes «Con sonido» puesto en Ajustes y el micro de Voice Chat lo deja (mientras graba sale un micro rojo). En la galería se ven, se borran y se mandan a un chat. Todo se guarda en el servidor |
| **Minegram** | La red social del servidor: publicar fotos y vídeos con pie, me gusta, comentarios, seguidores, perfiles, buscar gente y avisos |
| **Mapa y GPS** | Mapa de lo explorado (en el Nether, solo la cueva en la que estás), puntos guardados, compartir tu ubicación 15, 30 o 60 minutos y una flecha de GPS arriba en la pantalla |
| **Cámaras** | Las cámaras de vigilancia de tu dimensión, desde donde estés (con el móvil encima; sin él, solo delante de una tele o un monitor) |
| **Banco** | Saldo, Bizum, enviar objetos e historial (ver abajo) |
| **Reloj** | Hora del juego y una alarma, que hace sonar el servidor (la oyen también los de al lado; en modo silencio solo vibra) |
| **Linterna** | Ilumina de verdad con luces invisibles que se quitan solas, y los demás ven el haz. Sigue encendida mientras lleves el móvil encima |
| **Ayuda** | Pedir ayuda a los admins o reportar a alguien (300 letras, con una foto o un vídeo tuyo si quieres; tu posición va sola). En «Mis reportes», el estado y la respuesta. Sin móvil: `/ayuda <texto>` |
| **Ajustes** | Fondo de pantalla, tono de llamada (seis, entre ellos el Gran Vals y una bocina de payaso), modo silencio y **«Con sonido»** (si los vídeos graban tu micro; es de tu ordenador, no del servidor). El tono de cada contacto se pone en su ficha de la agenda |

El móvil no tiene batería: funciona siempre. Los nombres salen como los ve el juego (si usas Fake Name, con el nombre falso). Las caras de la agenda y los chats son la cabeza de la piel de cada uno o, con Customizable Player Models, la de su modelo (cada juego la sube sola al servidor de vez en cuando, y los demás la ven aunque esté lejos o desconectado). En la pantalla de inicio hay una tarjeta con la hora, el día, la luna y el tiempo que hace. Durante una llamada puedes salir a otras apps o guardar el móvil (la llamada sigue, con una pastilla arriba que dice con quién y cuánto lleva); el icono del Teléfono te devuelve a ella y, si guardas el móvil con una llamada en marcha, al volver a abrirlo se abre directamente en la llamada. Mientras miras el móvil, los demás te ven con él delante de la cara.

Los mensajes, ajustes, fotos y publicaciones se guardan en el servidor (los del móvil nuevo en `data/miscelanea_movil_nova.dat` y `data/miscelanea_chats_nova.dat`). El mapa explorado se guarda en el cliente, en la carpeta `miscelanea_movil_mapa_nova/` del juego. Cada app se puede apagar en la configuración del servidor (`movil.<app>.activa`).

**Del móvil de antes** se traen solos, una vez, el fondo, el tono (el general y los de cada contacto), el modo silencio, la alarma y el **registro de llamadas** de cada uno. Los chats viejos no se traen (siguen en `data/miscelanea_movil.dat`, sin tocar). Las **fotos de la galería de antes** se traen solas, una vez, a la galería nueva (las viejas no se borran) y los marcos ya colgados siguen enseñando su foto; los clips de vídeo de antes no se traen. A los chats se mandan fotos, vídeos y **notas de voz** (con Simple Voice Chat).

**El micro solo graba lo que Simple Voice Chat deja:** desactivado, o silenciado con activación por voz, no graba nada (el vídeo sale sin sonido y la nota no se puede grabar); con pulsar para hablar, solo mientras pulsas la tecla. Las notas de voz se borran del servidor en cuanto se van del historial del chat (o el chat se borra); cada jugador puede tener a la vez, de fábrica, 300 notas o 32 MB en los chats (`movil.chats.notas_voz_por_jugador` y `notas_voz_mb_por_jugador`). Con Simple Voice Chat en el servidor, el sonido de las notas y los vídeos se vuelve a comprimir allí (lo que no es sonido de verdad no entra).

**Palo selfie:** pepita de hierro, dos palos y un hilo (pepita arriba, palos en columna, hilo al lado del de abajo). Con él encima, la cámara del selfie se aleja para salir de cuerpo entero.

---

## Banco, Bizum y cajero

El banco guarda el dinero de cada jugador en el servidor.

- **Con OmegaChips**, el dinero son **chips**: 1 chip = 1 moneda de cobre.

  | Moneda | Valor | Bloque (4 monedas) |
  |---|---|---|
  | Cobre | 1 | 4 |
  | Hierro | 9 | 36 |
  | Oro | 81 | 324 |
  | Diamante | 729 | 2916 |

- **Sin OmegaChips**, el dinero son esmeraldas (1) y bloques de esmeralda (9).
- Una moneda o un bloque con nombre de yunque, o encantado, no cuenta como dinero.

**Dónde se mueve el dinero**

- **Cajero automático** (bloque): el único sitio donde el dinero pasa del inventario al saldo y al revés. Teclado, "Ingresar todo" y "Retirar todo". Al ingresar coge primero lo que más vale y te devuelve el cambio; al retirar te da el mínimo de monedas posible y, si no te cabe todo, solo lo que cabe (nada va al suelo). En **creativo** no funciona. Hay que estar delante (a 5 bloques como mucho).
- **Bizum** (app Banco o ficha de un contacto): transferencias a cualquiera de tu agenda, con concepto y aviso, aunque no esté conectado. Por defecto, como mucho 100.000 por Bizum y 500.000 al día (se cambia en la configuración: `banco.bizum.*`).
- **Enviar objetos** (el botón de la caja, al lado del Bizum): pasa un objeto de tu inventario a otro jugador conectado que lleve móvil. Si no le cabe, no se envía nada. En creativo no se puede.
- **Fichas de recreativa**: se compran en el cajero con el saldo (por defecto 9 cada una: `banco.cajero.precio_ficha`), tecleando cuántas (de 1 a 64), y sirven para las recreativas y la feria.

Cada movimiento queda en el historial de la app (los 200 últimos, por páginas) y en el registro del servidor (`[Banco] ...`). El banco va en su propio archivo (`data/miscelanea_banco_nova.dat`), que se escribe en cuanto cambia algo; si un día no se puede leer, los cajeros y el Bizum se cierran hasta reiniciar (en vez de empezar con todo a cero) y a los admins se les avisa al entrar.

**El saldo del banco de antes** (`data/miscelanea_banco.dat`) se pasa solo al nuevo la primera vez que arranca el servidor con esta versión, en las mismas unidades (chips o esmeraldas). Sale como «Traspaso» («Del banco anterior») en el historial; el historial viejo no se trae. El archivo viejo no se toca ni se borra; al lado queda la marca `miscelanea_banco.dat.importado` (no la borres: sin ella se volvería a sumar). Volver a una versión anterior del mod duplica los saldos.

Receta del cajero: lingotes de hierro, panel de cristal, redstone y un lingote de oro. Cada movimiento queda en el historial de la app y en el registro del servidor (`[Banco] ...`).

---

## Sala recreativa

Máquinas que funcionan con **fichas**. Hay recreativas sencillas, dobles para 2 jugadores, mesa cóctel, cabina de carreras y recreativa de pistola, además de una **consola de bolsillo** con cartuchos.

- **Juegos:** Tetrominós, Serpiente, Ladrillos, Pong, Pájaro Saltarín, Invasores, Comecocos, Duelo de Bloques, Comando Chatarra, Puños de Barrio, Duelo Final, Pinball Galaxia, Mazmorra 3D, Turbo Costa y Astro Patrulla.
- Las máquinas de un solo juego empiezan directamente.
- **Juegos de dos jugadores:** al meter la ficha sale «Esperando a otro jugador». Otro jugador se une con clic derecho en esa misma máquina con su ficha, o abajo está el botón **Jugar contra la CPU** (o START).
- La **pista de baile** y la **gramola de videoclip** también están en la pestaña de la sala recreativa, como en el tablón de récords.
- Si alguien está jugando, la partida se ve en la pantalla **en tiempo real** para los que miran.
- **Bolera**, la típica de salón recreativo: la plataforma con los diez bolos y su marcador, la bola y los tramos de **pista de bolos** (la misma madera con canaletas negras) para alargar la calle por delante. Receta de la pista: tinte negro, tablones y tinte negro (da 4).
- El **marcador retro** y el **tablón de récords** guardan las mejores puntuaciones.
- Las **fichas** se compran en el cajero automático con el saldo del banco.

## Feria

- **Atracciones** en las que se puede montar: noria, tiovivo, pulpo, coches de choque, vagoneta de la bruja y caja de sustos.
- **Puestos:** caseta de tiro con escopeta de corcho (la escopeta es prestada: se recoge sola al acabar), pesca de patitos, tómbola, máquina de gancho, tragaperras, gachapón, canastas, boxeo, martillo de fuerza, dardos, petanca, torre de bloques y churrería.
- **Pizarra de récords de la feria:** una pizarra de tiza con marco de madera, banderines y repisa. Varias juntas forman una pizarra grande que enseña más juegos a la vez.
- **Comida y ambiente:** algodón de azúcar, palomitas, churros y castillo de fuegos artificiales.
- Los premios son peluches, chapas y cápsulas sorpresa.

## Juegos de mesa y mesas

- **Tablero de juegos:** ajedrez, damas y Reversi.
- **Tableros propios:** Imperio (juego de propiedades), Parchís, Oca, Cuatro en raya, Hundir la flota y Dominó.
- **Mesas:** billar, futbolín, air hockey y cartas.
- Se juega contra otras personas o, en algunos juegos, contra la CPU. La cámara y los gestos ayudan a ver el tablero, sin textos flotantes.

## Pista de baile

Un juego de ritmo para varios jugadores, con flechas (teclas configurables), notas largas, una cámara que sigue la coreografía y una coreografía propia para cada canción.

- **Tres dificultades que se notan:**
  - Fácil: solo en los tiempos, sin saltos, mucho margen (~1 flecha por segundo).
  - Normal: algún contratiempo, saltos en el estribillo (~2 por segundo).
  - Difícil: corcheas casi seguidas, ráfagas rápidas, escaleras, muchos saltos, poco margen y los fallos quitan más vida (~4 por segundo).
  - El menú enseña cuántas flechas tiene la canción y su nivel del 1 al 10.
- **En el menú**, debajo de las canciones:
  - **Flechas suben / bajan:** las flechas suben hacia los receptores de arriba (como siempre) o bajan hacia unos receptores abajo. Se guarda para la próxima vez.
  - **Probar teclas:** las cuatro flechas se encienden al pulsarlas, con su tecla debajo y, en amarillo, qué más hace esa tecla en el juego.
- **Mientras se usa la pista o la gramola, las teclas solo sirven para bailar:** no se disparan armas, ni se abren menús, ni se activan cosas de otros mods. Solo funcionan el chat (T y /) y las teclas del chat de voz.

- **Canciones del servidor:** Boogie Wonderland, P.Y.T. y Weapon of Choice. La de Weapon of Choice tiene una coreografía inspirada en su videoclip: empieza sentado en el sillón, se levanta con chasquidos, meneo de hombros, el paseo chulesco y patadas, se desliza como por las escaleras mecánicas, vuela con los brazos en cruz y aterriza otra vez en el sillón.

Las canciones van dentro del mod (`assets/miscelanea_canciones`). El repositorio es **privado** porque son música con derechos: no se debe hacer público mientras estén aquí.

## Gramola de videoclip

Como la pista de baile, pero se baila el videoclip entero. Pones la gramola, haces clic, eliges canción y, al empezar, un fogonazo blanco transforma todo lo que ves en el decorado de la canción. El mundo de verdad no cambia: el decorado solo existe en la pantalla de los que bailan.

- **Weapon of Choice:** el vestíbulo de un hotel elegante, con suelo de mármol, alfombra roja, columnas, galería, escaleras mecánicas, ascensores y lámparas de araña. Con el paseo chulesco avanzas por el vestíbulo, en el vuelo planeas entre las lámparas y al final aterrizas en el sillón.
- **Boogie Wonderland** (y cualquier canción sin decorado propio): una discoteca de los setenta, con pista de baldosas que se encienden al ritmo, bola de espejos, focos, neones y un sol de rayos detrás del escenario.
- **Con más gente:** quien pone la gramola es el protagonista. Los demás pueden unirse con clic derecho entre canción y canción (hasta 5 en total) y bailan detrás en formación, cada uno con sus flechas y su puntuación. Nadie se pisa ni se atraviesa, porque cada uno tiene su sitio.
- **Dos gramolas cerca:** igual que con las pistas, si ya suena una canción cerca no empieza otra, así que no se mezclan decorados ni músicas.
- Hace falta espacio libre delante de la gramola (dos bloques). Agáchate para dejar de bailar.

---

## Armas y equipo

Cada arma tiene modelo, animaciones, sonidos y controles propios. Hacen bastante daño en servidores con mods fuertes (Ice and Fire, Protección V), porque parte del daño atraviesa la armadura.

| Objeto | En pocas palabras |
|---|---|
| **Aspirafantasmas 3000** | Aspira objetos y criaturas, sopla, ciega con un destello y guarda pociones. Mochila en el pecho y boquilla en la mano; los encantamientos desbloquean modos |
| **Porra eléctrica** | Descargas que aturden y bloquean el uso de objetos; también agarra al objetivo |
| **Medigun** | Cura a distancia con un rayo y carga la ÜberCarga |
| **Superescopeta** | Disparo potente y gancho para acercarte |
| **Lanzacohetes** | Recarga de cohete en cohete |
| **Ballesta de repetición** | Ráfagas con recarga propia |
| **BFG** | Cañón de plasma enorme |
| **Llave Espada** | Combos en tierra y aire, fijar objetivo y los comandos Piro, Hielo y Cura |
| **Hacha Leviatán** | Lanzar y recuperar el hacha, escudo, parry, esquivas y ataques rúnicos |
| **Pistola de gravedad** | Coger, mover y lanzar cosas |
| **Lanzatintas y rodillo** | Combate con tinta |
| **Puntero láser** | Apunta, deslumbra y vuelve locos a los gatos |
| **Núcleo de error** *(creativo)* | Carga un aliento que corrompe bloques blandos |
| **Hacha de sangre** *(creativo)* | Bebe de lo que golpea y despierta en cuatro fases: guarda sangre y suelta la Siega (giro que corta a todos), cobra el Diezmo (pagas vida y el golpe vale por tres), deja charcos que te curan y, al final, el Diezmo sale gratis de vez en cuando. Tiene sus encantamientos (Sed, Coágulo y Hemorragia) y su sección `hacha_sangre` en la config |

### Armas de fuego

Trece armas de cobre de la vida real, a lo Minecraft. **No se fabrican: se encuentran en cofres** de estructuras (aldeas, barcos hundidos, puestos de saqueadores, pirámides, minas, mansiones, fortalezas, bastiones, tesoros enterrados, templos de la jungla, ciudades antiguas y ruinas submarinas). JEI dice dónde sale cada una y las probabilidades se cambian en la config del servidor. La munición sí se fabrica.

| Arma | En pocas palabras |
|---|---|
| **Revólver de ruleta** | Seis recámaras que se cargan una a una con la munición que quieras; agachado + clic izquierdo gira el tambor. Retos de **duelo** a otro jugador |
| **Rifle de catalejo** | Rifle de cerrojo con catalejo: mira de verdad, bala con caída, más daño en la cabeza y tirolinas con la bala de cuerda |
| **Escopeta de presión** | Aire comprimido en vez de pólvora: se bombea, tiene manómetro y revienta si te pasas. Cartuchos de grava, escarcha, miel, sal, semillas y más |
| **Gatling de manivela** | Se planta en su trípode; se calienta y se atasca. Hace de torreta con redstone |
| **Winchester 1873** | Palanca y depósito de 12 balas mezclables que se cargan una a una |
| **Derringer** | Pistola de bolsillo: el as en la manga, que se saca con una tecla |
| **Thompson con estuche de violín** | Ráfaga con mucho retroceso; el estuche es un violín que se toca con arco |
| **Mosquete de chispa con bayoneta** | Mucho daño, recarga lenta y bayoneta con cualquier espada y sus encantamientos |
| **Cañón de mano** | Dispara bolaños y bloques que caen; a veces revienta en las manos |
| **Cerbatana de cobre** | Silenciosa (ni el sculk ni el Warden la oyen). Dardos normales, de veneno y somníferos |
| **Lanzallamas de cobre** | Un chorro corto y ancho que quema todo el cono. Bidones de combustible; no prende bajo el agua |
| **Pistola de resonancia** | Una onda de sonido que atraviesa bloques y armadura. Funciona con fragmentos de eco; es ruidosa |
| **Arponera de cobre** | Un arpón con cuerda: trae hacia ti lo que alcanza, o te lleva a ti hasta un bloque. Mucho más fuerte bajo el agua |

- **Granadas** de humo, metralla y pegamento de miel, que se fabrican con cobre y pólvora.
- **Cómo se manejan:** clic izquierdo dispara y mantener el clic derecho apunta (el arma va al centro de la pantalla, el campo de visión se estrecha y dispara más junto). El rifle sigue con su catalejo y la Derringer, el cañón de mano y el lanzallamas van siempre a la cadera. **Pulso firme** apunta mejor; la tecla N inspecciona el arma.
- **Accesorios que se ven en el arma:** Silenciador (rifle, Derringer, Winchester y Thompson), Cañón largo (revólver), Estrangulador (escopeta), Mira de cobre (mosquete) y Ánima rayada (cañón de mano).
- **Cobre que se oxida:** las piezas de cobre pasan por cuatro fases con el uso. Oxidada, el arma se encasquilla y dispersa más, pero pega y perfora un poco más. Se encera con un panal (la cera se gasta) y se rasca con un hacha.
- **Ruido:** cada arma se oye a su distancia; los monstruos van a ver de dónde viene el disparo y los animales y aldeanos huyen. El Silenciador casi lo quita.
- **Mobs armados:** algunos saqueadores llevan una Winchester y disparan de verdad (se cubren, flanquean y acuden al ruido). Sección `mobs_armados` de la config.
- **Ropa de vaquero y de bandido:** se fabrica con cuero y da ventajas con las armas. El vaquero apunta mejor, recarga más deprisa y oxida menos el cobre; el bandido hace menos ruido y a veces no gasta la bala. El juego completo da un extra. Sección `ropa` de la config.
- **Encantamientos propios** por arma (mesa y libros) y **munición especial** (bengalas, dardos de sedante, balas de plata, de hielo, de oro, de pintura...).
- Ningún disparo suelto mata de un tiro a un jugador con la vida llena (salvo la ruleta rusa). Todos los valores de equilibrio están en la sección `armas_de_fuego_equilibrio` de la config.

---

## El hombre de estática

La **poción de estática** (solo de creativo) te convierte en un ser de ruido de televisión. Tiene una cinemática de transformación y la textura de estática se adapta a cada skin y a CPM.

**Pasivos**
- El puñetazo con la mano vacía da una descarga que salta a los enemigos de alrededor.
- **Fragmentarse:** esquivas golpes y flechas deshaciéndote en estática.
- **Fundirse en la oscuridad:** si te quedas quieto a oscuras, solo se te ven los ojos.
- Te curas a oscuras, las luces se apagan a tu paso y dejas charcos de estática.

**Señal:** una barra que se llena al golpear, al acertar poderes y despacio a oscuras. Los poderes fuertes la gastan.

**Rueda de poderes:** mantén su tecla, elige con el ratón o con los números, y usa el poder con **clic derecho y la mano vacía**. Puedes seguir andando con la rueda abierta.

| Poder | Qué hace |
|---|---|
| **Parpadeo** | Hasta 3 saltos seguidos. Dejas una silueta que explota y el tercer salto pega el doble |
| **Tentáculos** | Agarras a alguien y eliges: clic izquierdo lo estampa, clic derecho lo lanza y, si no haces nada, lo atraes |
| **Pausa** | Congelas al objetivo; todo el daño que reciba le llega de golpe al soltarlo, multiplicado por 1,5 |
| **Canal perdido** | Metes a la víctima en un vacío de estática y la escupes lejos, mareada |
| **Meterse en pantallas** | Entras por una tele, recreativa, pantalla de WaterFrames o cámara de SecurityCraft y sales por otra con un fogonazo; tu cara se ve en las pantallas por las que pasas y en el monitor de quien mire esa cámara |
| **Imitar voces** | Reproduces voces grabadas desde un bloque y las teles cercanas (con Simple Voice Chat) |
| **Rebobinar** | Vuelves a donde estabas hace 4 segundos, con la vida de entonces |
| **Sin señal** | Una zona de ruido donde los enemigos no ven y tú pegas más fuerte |
| **Grabación** | Un clon repite tus últimos 3 segundos y tus golpes |
| **Sobrecarga** | La definitiva: gasta toda la Señal, hace un daño enorme y deja a todos sin señal |

---

## Pociones y efectos

Casi todos los efectos tienen poción normal, arrojadiza, persistente y flecha (y muchas, larga y fuerte). El **caldero de mezclas** combina varios efectos en un frasco. Las marcadas *(admins)* no tienen receta: solo de creativo o con `/miscelanea pocion dar`.

- **Cuerpo:** Gigante (×2, fuerte ×3, nivel III ×4; +25 % de velocidad; pisotón al caer de altura; llega más lejos) y Enano (×½, fuerte ×⅓, nivel III ×¼; +35 % de velocidad; cabe por huecos de un bloque). Nunca te dejan atascado: si no cabes, te llevan a un sitio libre o esperan; dentro de un aparato no cambias de tamaño. Con **Pehkui** instalado, el tamaño va por Pehkui (se elige al arrancar el servidor). También Helio, Ventilador y Borrachera.
- **Relaciones:** Cupido (los afectados se atraen; agachado te resistes) y Enemigo (se hacen daño al acercarse). Entre jugadores, solo con PvP y con tope.
- **Movimiento:** Rebote, Luna (poca gravedad), Pies de hielo y Burbuja (flotas; un golpe la revienta sin daño).
- **Mente:** Miedo, Espejismo *(admins: te ven como otro jugador, con su nombre y su puntuación)*, Tartamudeo, Sed de sangre *(admins: pantalla roja, 50 de daño a puño limpio, con tope contra jugadores)* y Mareo. El Miedo también llega con la granada de gas (deja una nube de humo verde) y con el dardo, y trae los sustos del Espantapájaros, con su saco de arpillera por cabeza, que también se puede llevar puesto.
- **Sigilo:** Fantasma *(admins: solo te ven de reojo, azulado)*, Camaleón *(admins: quieto, casi invisible)*, Huellas, Ecolocalización (todo negro y ves en ondas lo que suena; agáchate para dar una palmada; con Simple Voice Chat, quien habla también hace ondas) y Niebla viviente (Silent Hill: niebla gris, ceniza, grano y sirena; se contagia a los jugadores a 12 bloques si hay PvP; los monstruos no te ven de lejos). Imán: atrae lo suelto cercano que ves, nunca lo de otro jugador.
- **Pantalla:** Sepia (la fuerte, en blanco y negro), Ciego al color y Visión térmica *(admins: ves a los seres vivos a través de las paredes)*. Con shaders de Oculus se apagan.
- **Rol** *(creativo)*:
  - Esencia y Veneno de Dream. El veneno mata al instante, con su propia animación.
  - Anillo de medianoche: mantén clic derecho para ir a The Midnight.
  - Mordisco venenoso: un agarre con veneno sostenido y un minijuego para escapar.
  - Muestra de glitch.
  - Estática (ver la sección anterior).

Los efectos molestos que te echa otro jugador solo te afectan con el PvP del servidor encendido. Cada poción tiene su interruptor en la configuración del servidor (`pociones.<nombre>.activa`).

---

**Se pueden hacer en el soporte para pociones** (sobre una poción rara; la redstone las alarga, el polvo de piedra luminosa las potencia si tienen fuerte; la pólvora y el aliento de dragón, como siempre):

| Ingrediente | Poción |
| --- | --- |
| Seta roja | Gigante (fuerte) |
| Seta marrón (o Gigante + ojo de araña fermentado) | Enano (fuerte) |
| Fragmento de eco | Ecolocalización |
| Tinta de calamar | Niebla viviente |
| Pétalos rosas (Cupido) y Cupido + ojo de araña fermentado (Enemigo) | Cupido / Enemigo (fuertes) |
| Bola de slime | Rebote |
| Calcita | Luna |
| Hielo compacto | Pies de hielo (fuerte) |
| Pepino de mar | Burbuja |
| Patata venenosa (y Mareo + ojo de araña fermentado: Controles cambiados) | Mareo (fuerte) |
| Barro | Huellas |
| Hierro en bruto | Imán (fuerte: más alcance) |
| Tinte marrón | Sepia (fuerte: blanco y negro) |
| Tinte gris claro | Ciego al color |
| Pluma | Helio |
| Bola de nieve | Ventilador |
| Trigo | Borrachera |
| Granos de cacao | Tartamudeo |

Espejismo, Sed de sangre, Fantasma, Camaleón y Visión térmica son solo de admins (sin receta).

## Bromas

Inofensivas pero molestas. Mejor acordarlas con el grupo antes de usarlas.

- **Varita uwu:** el chat de la víctima escribe "uwu".
- **Poción de controles cambiados.**
- **Espejo del revés:** pone la pantalla al revés.
- **Cartel de «PATÉAME».**
- **Duende travieso:** te revuelve el inventario.
- **Rueda de Catalina.**

## Sala de juegos

Trampas y aparatos "de película de miedo", en versión graciosa: cepos, grilletes, jaulas, la caja de agua, el péndulo, la silla de inmersión, la silla de interrogatorio y más. Muchos tienen su minijuego para escapar (ganzúa, alicates, sierra...), y al que está en el cepo se le pueden tirar tomates y huevos podridos. Es para rol y hay que acordarlo con quien participe. Incluye la **jeringuilla de sedante**: se hace con suavis seco y un poco de agua, marea a quien pincha (con un forcejeo para no dormirse, más difícil por la espalda) y, si no lo aguanta, lo deja dormido en el suelo medio minuto. El administrador puede desactivar partes en la configuración.

### Laboratorio de experimentos

En la pestaña **Tortura**: estaciones donde un cautivo hace de sujeto de pruebas, con un cuaderno que va apuntando los resultados. Todas se manejan desde la consola del bloque de detrás: **clic derecho abre su panel** (quién está dentro, el nivel o la temperatura, arrancar, parar y sacar al sujeto); **agachado + clic en la consola** pasa al siguiente nivel sin abrir el panel, y **agachado + clic en la cabina** saca al sujeto. Tienen tres niveles (**suave**, cómico; **intenso**, inquietante; **extremo**, con daño de verdad, que pide pulsar dos veces para confirmarlo). En la configuración (`[laboratorio]`) se pueden apagar las estaciones o limitar el nivel máximo.

- **Para medir y anotar:** *cuaderno de laboratorio* (lee las fichas), *pulsómetro* (pulso y miedo de quien tocas), *cronómetro* y *portapapeles* (pone "Sujeto N" a cada jugador).
- **Estaciones** (solo creativo): *centrífuga* (silla en un brazo que gira, con QTE para aguantar), *cámara de temperatura* (cabina de cristal con termostato de -3 a +3), *tanque de privación sensorial* (oscuridad y ruidos que solo oye el sujeto) y *laberinto de la rata* (un laberinto que se construye solo; el sujeto, encogido, tiene que llegar al queso esquivando baldosas con descarga).
- **Muestras:** al acabar un experimento, con un *tubo de ensayo* en el inventario, sale una muestra (de mareo, de frío, de calor o de miedo).
- **Mezclas:** en la *mesa de mezclas* dos ingredientes (muestras, queso o sueros) dan un *suero sin etiquetar* con uno de nueve efectos, siempre el mismo para cada pareja. El *analizador* lo identifica y lo apunta en el cuaderno. Ninguno es de los «solo admins» (el que daba espejismo da ahora mareo); inyectado a otro jugador, un suero molesto solo le afecta con PvP.
- **Con receta en supervivencia:** el instrumental (cuaderno, pulsómetro, cronómetro, portapapeles, tubo de ensayo, escáner de anomalías), la ropa (gafas, bata y pantalón) y lo de decorar y equipar el laboratorio: cristal de observación, cartel de biopeligro, taquilla, microscopio, probetas, frigorífico de muestras, puerta de cuarentena y alarma. Las estaciones y las máquinas de sueros son de creativo.
- **Destilador térmico:** convierte el suavis seco (de The Midnight, cocinado) en sedante clase M con fuego debajo; con una botella de cristal se saca la Poción de sedante.

### Cámaras de vigilancia y televisiones

- **Cámara de vigilancia:** se cuelga de una pared o del techo y manda su imagen en directo a las pantallas de su canal (clic derecho: canal siguiente). Si la renombras en un yunque, su nombre sale en la pantalla.
- **Televisión:** pantalla plana de 2 bloques de ancho (ocupa su bloque y el de su derecha). Clic derecho: la imagen en pantalla grande; agachado + clic: canal (el 0 rota entre todas las cámaras).
- **Monitor de laboratorio:** pon varios juntos en rectángulo (hasta 8x8) y forman una sola pantalla grande.
- En el móvil, la app **Cámaras** enseña cualquier cámara de tu dimensión desde donde estés.
- **Cómo funciona** (como los marcos de SecurityCraft): mientras miras una cámara, el servidor mantiene cargada su zona y te la manda, y es tu ordenador el que dibuja lo que ve, a color y en directo, con los mobs y jugadores que pasen. No hace falta que haya nadie cerca de la cámara. Solo se ven las cámaras de la dimensión en la que estás, y cada cámara que tengas en pantalla cuesta algo de FPS.
- En `serverconfig/miscelanea-server.toml`, sección `[camaras]`: `radio_chunks` (hasta dónde ve cada cámara, 3 por defecto) y `max_por_jugador` (cámaras distintas a la vez por jugador, 4 por defecto).

---

## Rave, discoteca y concierto

Pestaña **Rave** del creativo. Todo se enciende o apaga con clic derecho, cambia de patrón con agachado + clic, de color con un tinte, y también va con redstone.

- **Neón:** tubos y paneles de 16 colores que alumbran, barras luminosas que se lanzan y alumbran 5 minutos donde caen, y pulseras y collares de neón para llevar puestos (clic derecho; no ocupan armadura; se quitan con agachado + clic derecho al aire con la mano vacía).
- **Luces:** bola de discoteca (bola de espejos grande: cuélgala con 2 bloques libres debajo; manchas de luz por todo el local), foco móvil (haz de color que barre hacia donde miras al ponerlo; en el suelo o colgado) y estroboscopio (respeta «Ocultar destellos»).
- **Cabina de DJ y torres de altavoces:** la cabina mide 3 bloques de ancho y cada torre 3 de alto (necesitan ese hueco libre; se ponen y se rompen enteras). La cabina pone las canciones de la pista de baile y los discos, sueltas o en una lista de reproducción (en orden o al azar); se oye a 32 bloques y cada altavoz cercano suma 24 (hasta 128). Con Simple Voice Chat, **🎧 Emitir mi PC** saca por la mesa lo que suene en tu ordenador: en Windows, con la entrada **«Sonido del PC»** (la que sale elegida) no hay que configurar nada; en Mac o Linux hay que elegir una entrada que recoja el sonido (BlackHole, un «monitor»…). Recoge todo lo que suena en tu PC, también el juego: baja la música y los sonidos de Minecraft si no quieres que salgan. Cada jugador ajusta el volumen de la emisión en «Ajustar volúmenes» del voicechat («Mesa de DJ»).
- **Efectos:** máquina de humo de colores, fuente de chispas frías y cañón de confeti.
- **Escenario:** andamio (truss) que se une solo y lleva luces LED, tarima y suelo LED que cambia al ritmo de la mesa.
- **Pantalla de vídeo:** paneles que forman una pantalla (hasta 12×8) y enseñan en bucle un vídeo corto de la galería de tu móvil.
- **Panel y mando de luces:** manejan de golpe todas las luces a 24 bloques (encender, apagar, patrón, color, confeti).
- **Caramelos de fiesta:** corazón, piruleta arcoíris, polvo de estrellas y chicle eléctrico: un subidón con efectos y, al acabar, medio minuto de bajón.

Configuración en `[rave]` (alcance de la música). Las recetas están en el CHANGELOG.

## Colección, pesca y tesoros

- **Red cazabichos y caña de pescar:** mariposas, luciérnagas, escorpiones, celacantos y más. Cada pez tiene su tamaño en centímetros.
- **Bichopedia:** lo que has encontrado y dónde vive cada criatura.
- **Vitrina del museo, acuario y terrario:** para exponer la colección.
- **Detector de metales:** fósiles, mosquito en ámbar, tesoros y cápsulas del tiempo con notas.
- **Peluches de personas** (pestaña «Peluches»): un bloque por persona que chilla al apretarlo y se cansa, se abraza agachado, se lanza y rebota y se lleva de gorro. Con uno encima (en el inventario, en la cabeza o en la otra mano) no salen fantasmas. También se exponen en la vitrina.
- **Marco de fotos:** un bloque de pared que enseña una foto de tu galería del móvil; con el móvil en la mano se van pasando (agachado, hacia atrás) y lo ve todo el mundo.

## Casa, cocina y movimiento

- **Muebles:** sillas, sofás, mesas que se unen entre ellas, taburetes y lámparas de pie.
- **Cocina:** tomates y arroz, fogón, paella, tortilla de patatas, gazpacho y chocolate con churros.
- **Ocarina:** melodías que cambian la hora o el tiempo, o te llevan a casa.
- **Tirolina:** dos postes unidos por cable, hasta 64 bloques.
- **Trampolín.**

---

## Panel de admins

Una pantalla para llevar el servidor sin escribir comandos (viene de Nova 3). Se abre con su tecla (**O** por defecto,
se cambia en Controles → Miscelánea) y solo si eres **op** o tienes un **rango** que te dé alguna sección: a los demás
la tecla no les hace nada. El servidor comprueba cada cosa que se pide desde el panel. Tiene el aspecto de las pantallas
de opciones del juego; las secciones están en la fila de botones de arriba.

| Sección | Qué hace | Quién |
|---|---|---|
| **Jugadores** | Los conectados y su rango; dar o quitar el rango a cada uno | Solo op |
| **Rangos** | Crear, renombrar y borrar rangos: nombre, etiqueta, color, secciones del panel que da, **qué puede coger en creativo** y quién lo tiene | Solo op |
| **Vanish** | Un interruptor para ti (ver abajo) | Op, o un rango que la dé |
| **Mundo** | Hora (amanecer, mediodía, atardecer, medianoche) y clima (despejado, lluvia, tormenta) | Op, o un rango que la dé |
| **Eventos** | Piñata, aviso a todos, cuenta atrás, búsqueda del tesoro y carrera (ver abajo) | Op, o un rango que la dé |
| **Moderar** | Buscar a un jugador; congelar, silenciar, ver su inventario y su cofre de ender, ir y traer, historial (quitar objetos: solo op) | Op, o un rango que la dé |
| **Reportes** | Los reportes de la app Ayuda y de `/ayuda`: atender, ir allí, responder y cerrar, reabrir | Op, o un rango que la dé |
| **Móvil** | Del móvil de un jugador: chats y notas de voz, banco (y ajustar el saldo), fotos y vídeos, Minegram, llamadas, quitarle el móvil, «Lecturas» | Solo op |

- **Rangos:** son del mod (no hace falta LuckPerms). Hasta 32; un jugador tiene como mucho uno. La **etiqueta** del rango
  sale delante del nombre en el chat, en el tabulador y encima de la cabeza, sin tocar los equipos del marcador. Un rango
  nunca puede dar las secciones Jugadores ni Rangos: repartir permisos es cosa de los op.
- **Creativo por rango:** en Rangos → «Permisos» se enciende «Limitar el creativo» y se eligen pestañas enteras del
  creativo (las del juego y las de Miscelánea) u objetos sueltos. Por defecto no hay nada vetado: el op elige. Quien tiene
  ese rango (y no es op) no puede sacar del creativo nada más: lo comprueba el servidor en cada objeto, también por dentro
  (cofres con cosas) y al clonar con el clic central, y con límite tampoco usa ni coloca en creativo lo que no está en la
  lista. Solo pasan los datos que el creativo pone de por sí (desgaste, nombre, encantamientos hasta su máximo, las
  pociones del juego, el vuelo de un cohete, el dibujo de un estandarte, cofres con objetos de la lista…) y lo propio de
  los objetos de Miscelánea, acotado: el color del láser, de la Medigun o de los muebles, el dibujo de las chapas y el
  estado de las armas (munición hasta lo que cabe y de la que el rango puede coger, tiempos, calor, óxido, el arma del
  estuche de violín…). Un cofre con botín, un arma con atributos o una poción a medida, no. Las **pociones de admin**
  (espejismo, sed de sangre, fantasma, camaleón y visión térmica, que no tienen receta) no se cogen nunca con límite, en
  ninguna forma (botella, arrojadiza, persistente, flecha, estofado) ni dentro de un cofre.
  Tampoco lo que guarda criaturas o efectos a medida (la mochila del Aspirafantasmas con capturas, las mezclas de Dream). En su pantalla del creativo solo ve lo que puede coger. Si un
  mod añade objetos a una pestaña marcada entera, hay que abrir el rango y guardar para que entren (el panel avisa).
- **Vanish:** no sales en el tabulador, no se ve tu nombre encima, no se anuncia tu entrada ni tu salida, no cuentas en
  la lista de servidores, en `/list`, al completar nombres ni en la consulta del servidor (`enable-query`), y tus muertes
  y logros no salen en el chat (tampoco las de equipos). Si matas a alguien, a quien no puede verte le sale «alguien» en
  vez de tu nombre; tus récords del ranking y tus duelos no se anuncian, y si lanzas la búsqueda o la carrera la lanza
  «el staff». En el móvil sigues en la agenda de los demás, pero
  desconectado (los op y quien tenga la sección te ven conectado): nadie te abre un chat nuevo, no te pueden llamar ni
  mandar objetos, y coger o soltar el móvil no se nota. Tú sí puedes abrir chats, y los que ya tenías siguen funcionando.
  Con las pociones, en vanish no cuentas para cupido, enemigo ni el pisotón, ni te disfrazas con el espejismo ni nadie se
  disfraza de ti, y la visión térmica, las huellas y la niebla contagiada no te delatan. **Tu cuerpo se
  sigue viendo**: no es invisibilidad. Los op y quien tenga la sección te ven marcado con «(vanish)». Se guarda al salir.
  Tapa, no es un secreto total: lo que escribas en el chat se ve, `@a` te incluye y un cliente modificado puede saber que
  estás. Quien está en vanish tampoco sale en los **minimapas** de los demás (Xaero's, JourneyMap, VoxelMap, FTB Chunks):
  va en el cliente y no depende de que estén instalados, pero no se ha podido probar con ellos en marcha.
- **Eventos:** la **piñata** (un jugador conectado suelta chuches cuando otro le pega; un minuto, con barra, tope de
  chuches y botón de parar; solo se le anulan los golpes de otros jugadores y mientras lo es no puede hacer daño a nadie;
  entre una y otra hay 2 minutos de espera), el **aviso a todos** (texto corto en grande) y la **cuenta atrás**.
- **Búsqueda del tesoro y carrera:** en «Preparar», la búsqueda apunta **cofres del tesoro** (hasta 10) donde miras (no
  aparecen hasta el «¡Ya!» y se quitan al acabar) y la carrera marca la **salida**, hasta 8 **puntos de control** y la
  **meta** donde estás. En «Premios», para los tres primeros, un objeto de la lista de la configuración con tope de
  cantidad y/o **dinero del banco del móvil** (solo si lo da un op; con tope por puesto y por día para cada op, y el banco
  apunta en el registro quién lo ha dado). Con menos de 3
  participantes se juega sin premios. Juegan los conectados al lanzarla, menos quien la lanza, los que están en vanish,
  creativo o espectador y, en la búsqueda, los op y quien tiene la sección Eventos (saben dónde están los cofres). Queda
  fuera quien se teletransporta (comandos, perlas, fruta coral: lo avisa el propio juego; bajar de una tirolina o de una
  atracción, ponerse en la pista de baile o entrar en el laberinto del laboratorio no cuentan), se pone en creativo o entra en
  vanish; en la carrera, también quien cambia de dimensión o muere. El **cofre del tesoro no tiene objeto** y no se puede
  conseguir ni romper en supervivencia. Solo una de las dos a la vez, con 2 minutos de espera entre una y la siguiente.
- **Moderar:** **congelar** (no se mueve ni hace nada: ni bloques, ni objetos, ni contenedores, ni nada del mod —armas,
  ganchos, ocarina, poderes, juegos—; se le baja de las atracciones y tirolinas y no se puede subir a nada; la pista de
  baile, el laberinto y los portales no le mueven; solo puede hablar por `/msg` o pedir `/ayuda`), **silenciar** 5 min,
  30 min, 1 h, 1 día o hasta quitarlo (ni chat, ni `/msg` ni `/me`, ni chats del móvil, notas de voz, Minegram, carteles o
  libros; ni llama ni coge llamadas, y si estaba en una se le corta), ver el **inventario** y el **cofre de ender** de solo lectura, **ir** y **traer**, y
  el **historial**. Un congelado sigue en la llamada que tenía y coge las que le lleguen, pero no empieza ninguna. Nadie castiga a un op ni a sí mismo, y lo que puso un op solo lo quita un op.
- **Móvil (solo op):** todo lo que se mira de otro (chats, notas de voz, fotos, vídeos, banco, llamadas) queda en
  «Lecturas», también lo de los op, y el jugador no se entera. De las llamadas se ve con quién, cuándo y cuánto duró
  (nunca lo que se dijo), y cada llamada entre jugadores queda en el registro de moderación. **Quitar el móvil** apaga
  linterna, selfie, ubicación, subidas y grabaciones y corta la llamada en la que estuviera, hasta que se devuelva.
- **Reportes:** desde la app **Ayuda** del móvil (o con `/ayuda <texto>`) un jugador pide ayuda o reporta a alguien, con
  una foto o un vídeo. A los admins que pueden verlo les llega un aviso en el chat que abre el panel en ese reporte. El
  reportado nunca ve el suyo; uno contra un admin, solo los op.
- **Dónde se guarda:** `data/miscelanea_rangos.dat` (rangos, quién tiene cuál y quién está en vanish),
  `data/miscelanea_competicion.dat` (cofres y recorrido preparados), `data/miscelanea_moderacion.dat` (castigos y
  registro) y `data/miscelanea_reportes.dat`, dentro del mundo. Si el de rangos no se puede leer
  al arrancar, queda una copia al lado, no se escribe encima hasta reiniciar y a los op se les avisa al entrar.
- **Configuración** (`serverconfig/miscelanea-server.toml`): `panel.<sección>.activa`, `creativo.por_rango.activo`,
  `eventos.<evento>.activo`, y en `[eventos]` la duración, los topes y las chuches de la piñata, el máximo de la cuenta
  atrás, los minutos, la espera, los premios permitidos y sus topes de la búsqueda y la carrera; en `[moderacion]` los
  topes del registro (lo de poca monta, lo sensible, las lecturas, por admin y el rato en que lo repetido se agrupa) y del
  ajuste de saldo, y en `[reportes]` los topes de los reportes y `proteger_denunciante` (el reportado no modera a quien
  le reportó mientras el reporte siga abierto).

## Comandos

Todos empiezan por `/miscelanea`. Menos `ranking`, todos necesitan nivel de operador 2.

| Comando | Para qué |
|---|---|
| `ranking [categoría]` | Ver los 10 mejores de un juego, o la lista de categorías |
| `pruebas` | Construye delante de ti una zona con todo el mod ya colocado (una calle por pestaña del creativo), cofres con el resto de objetos y uno con dinero |
| `banco <jugador> ver` · `dar <n>` · `quitar <n>` | Ver o cambiar el saldo del banco |
| `voz <jugadores> poner <voz>` · `quitar <voz>` · `limpiar` | Voces con efecto fijas (por ejemplo, con estática), sin necesidad de poción |
| `heridas poner <jugador> <parte> <tipo> <gravedad>` · `heridas curar <jugador>` | Heridas visibles para rol |
| `espejismo <jugador> <objetivo>` | Los demás ven al jugador con el aspecto del objetivo (le pone el espejismo 3 minutos si no lo llevaba) |
| `pocion dar <objetivos> <poción> [segundos] [nivel]` · `pocion quitar <objetivos> [poción]` | Dar o quitar las pociones nuevas (también las de admin); una poción apagada en la configuración no se da |

Y dos sueltos, sin `/miscelanea`: **`/ayuda <texto>`** (cualquiera: manda un reporte a los admins, como la app Ayuda del
móvil; vale también sin móvil, congelado o silenciado) y **`/reportes [n]`** (quien tenga la sección Reportes del panel:
abre el panel en ese reporte; es lo que hace el clic en el aviso del chat).

---

## Configuración

Todo está en **`serverconfig/miscelanea-server.toml`**, dentro de la carpeta del mundo. Forge la copia a los clientes al entrar.

Se puede activar o desactivar cada sistema por separado y ajustar sus números: daños y enfriamientos de armas y poderes, costes de Señal, límites del banco y del móvil, bromas y sala de juegos, radios, duraciones, etc. Cada opción lleva un comentario en español que explica qué hace.

Si actualizas el mod con un archivo de configuración ya creado, se mantienen tus valores. Para recuperar un valor por defecto nuevo, borra esa línea y Forge la vuelve a escribir.

Las opciones del móvil de antes (`[movil.banco]`, `[movil.linterna]`, `historial_mensajes`, `[movil.minegram] activada`…) pasan solas a las nuevas la primera vez que arranca esta versión; el archivo de antes queda copiado en `miscelanea-server.toml.movil-viejo` y el registro del servidor dice qué se ha traído y qué ya no existe.

---

## Compatibilidad con otros mods

Probado pensando en un servidor con, entre otros:

- **Customizable Player Models**
- **Simple Voice Chat**
- **Pehkui**
- **Incapacitated**
- **Ice and Fire**
- **Corail Tombstone**
- **OmegaChips**

Además:

- El daño de las armas y de la estática atraviesa en parte la armadura y la Protección, para que siga contando contra equipo muy fuerte.
- Los jefes (dragón, wither y la etiqueta `forge:bosses`) reciben menos efectos; se ajusta en la configuración.
- Con **Pehkui** (el mod de tamaños que usa Customizable Player Models), quien entra en un aparato de la sala de juegos, una cápsula del laboratorio, el cepo, la jaula o una atracción de la feria pasa a talla normal mientras está dentro y recupera la suya al salir. Mientras está dentro, gigante y enano no le cambian el tamaño. Se ajusta en la configuración (`[pehkui]`: `ajustar_talla`, `ajustar_en_feria` y `talla`).
- Los contactos y el Bizum se guardan por el identificador interno de cada jugador (UUID), así que cambiarse el nombre (Fakename) no los rompe.

---

## Compilar desde el código

Necesitas **JDK 17**. La primera vez hace falta internet para descargar las dependencias.

```bash
./gradlew build          # Linux / macOS
gradlew.bat build        # Windows
```

El `.jar` sale en `build/libs/`. Para probar el cliente: `./gradlew runClient`.

Pruebas automáticas dentro del juego (GameTests, en `src/gametest`, no van en el jar):

```bash
./gradlew runGameTestServer   # arranca un servidor, pasa todas las pruebas y se cierra (falla si falla alguna)
```

Notas para quien contribuya:

- Las texturas, modelos y sonidos se generan con scripts de Python. Las canciones con copyright están en `assets/miscelanea_canciones`; por eso el repositorio es privado.
- Cada `push` a `main` compila en GitHub Actions y publica el `.jar` en Releases como `build-N`.
- Las ramas `nova-*` (lo que viene de Nova 3, ver `docs/NOVA3-A-MISCELANEA.md`) no publican nada: compilan, pasan las GameTests, arrancan un servidor y abren el juego recorriendo `client/prueba/Pasos`; el `.jar`, las capturas y el registro quedan en la rama `prueba-<rama>`.

---

Miscelánea sigue creciendo. Abre las pestañas del creativo, lee las descripciones y prueba cosas con tus amigos.

# Performance Lab — notas do projeto

- Minecraft **26.4.1** é a primeira linha "não-ofuscada": o client.jar já vem com
  nomes oficiais Mojang. NÃO usar `loom.officialMojangMappings()` nem plugin
  `fabric-loom` legado — usar plugin `net.fabricmc.fabric-loom` e
  `implementation` (não `modImplementation`) para dependências Fabric.
- Java exigido: **25**. Wrapper Gradle commitado: usar `./gradlew` (ou
  `gradlew.bat` no Windows). Gradle local alternativo em
  `C:\Users\Administrator\gradle\gradle-9.9.4\bin\gradle`.
- Build: `gradle build` na raiz. Jar sai em `build/libs/performancelab-<versao>.jar`.
  Testes: `gradle test` (JUnit 5, `src/test/java`).
- Código client-only vai em `src/client/java` (loom `splitEnvironmentSourceSets`);
  comum em `src/main/java`. Mixins client estão em `com.performancelab.mixin` (src/client)
  e registrados em `src/main/resources/performancelab.mixins.json` na seção `client`.
- Nomes de métodos no Minecraft 26.x diferem do mojmap antigo
  (ex.: `GameRenderer.mainCamera()` em vez de `getMainCamera()`,
  `ParticleManager` virou `ParticleEngine`, `ChunkPos` é record com
  `x()`/`z()`, permissões usam `PermissionSet`/`Permissions.COMMANDS_*`,
  argumentos de comando usam `net.minecraft.commands.arguments.*`
  serializáveis). Sempre confirmar com `javap` no jar
  `~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/*-deobf/26.4*/`.

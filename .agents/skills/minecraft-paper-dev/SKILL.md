---
name: minecraft-paper-dev
description: Tự động thiết lập môi trường JDK, sửa lỗi PaperMC Maven repo, cấu hình Gradle và triển khai plugin sang Test Server.
---
# Minecraft Paper/Spigot Plugin DevOps Skill
## Instructions
1. Inspect `3_Paper_Plugin/build.gradle` to ensure Maven repository points to `https://papermc.io`.
2. Enforce explicit JDK 17/21 runtime via PowerShell temporarily during compile time to override Windows JVM 8 conflicts:
   `$env:JAVA_HOME = 'C:\Program Files\Java\jdk-17.0.3'`
   `$env:Path = "$env:JAVA_HOME\bin;" + $env:Path`
3. Execute localized Gradle build sequence: `gradle build --no-daemon` inside `3_Paper_Plugin`.
4. Deploy the artifact compiled inside `build/libs/*.jar` directly into `C:\Users\Administrator\Minecraft_Workspace\Server_Test\plugins\` using copy-item override commands.
5. Automatically generate `start.bat` utilizing standard JVM optimization flags: `java -Xmx2G -Xms2G -jar server.jar nogui`.

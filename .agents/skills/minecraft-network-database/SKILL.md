---
name: minecraft-network-database
description: Thiết lập mạng Proxy động (Velocity/BungeeCord) và đồng bộ lưu trữ CSDL bất đồng bộ qua HikariCP (MySQL/MongoDB).
---
# Minecraft Network Cluster & Database Synchronization Skill
## Instructions
1. Map multi-server connection configurations inside velocity.toml or config.yml proxy files.
2. Manage asynchronous player data loading/saving events to database storage to prevent main-thread latency.

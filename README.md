# 💰 Minha Carteira

**Minha Carteira** é uma aplicação web para organização financeira individual e compartilhada.

## Docker, deploy e versões

O [guia de deploy](deploy/README.md) descreve os ambientes isolados de produção
e desenvolvimento, a publicação das imagens no GHCR e as tags independentes
`backend/v1.0.0` e `frontend/v1.0.0`.

Para iniciar o ambiente de desenvolvimento em containers:

```sh
bash scripts/init-env.sh dev
docker compose --env-file .env.dev -f compose.dev.yaml up -d --build --wait
```

Acesse http://localhost:3000. O banco de desenvolvimento tem volume próprio;
o deploy de produção usa `compose.yaml`, outro banco e HTTPS.

## 📌 Requisitos

Antes de começar, certifique-se de ter os seguintes softwares instalados:

### 🔧 Backend  
- **Java 17** ou superior  
- **Maven**  
- **IntelliJ IDEA Community Edition**  

### 🎨 Frontend  
- **Node.js**  
- **npm** (gerenciado pelo Node.js)  
- **VS Code**  

### 🔗 Outros  
- **Git** (é necessário ter uma conta no GitHub)  

## 🚀 Como Rodar o Projeto  

### 1️⃣ Clonar o Repositório  

Abra o terminal e execute:  
```sh
git clone https://github.com/wilsonufrj/myWallet.git
cd myWallet
```

### 2️⃣ Rodar o Backend  

1. Abra a pasta do **backend** no **IntelliJ IDEA**.  
2. Clique no **ícone de play** ao lado do símbolo de um **inseto** na barra superior.  
3. O backend estará rodando na máquina.  

### 3️⃣ Rodar o Frontend  

1. Abra a pasta do **frontend** no **VS Code**.  
2. No terminal, execute:  

```sh
npm install
```
(Este comando instalará todas as dependências do projeto.)  

3. Agora, inicie a aplicação com:  
```sh
npm run start
```

### ✅ Acesso à Aplicação  
Após alguns segundos, uma janela do navegador será aberta automaticamente, e o projeto estará pronto para uso! 🚀  

---

Se precisar de ajuda, sinta-se à vontade para abrir uma **issue** no repositório.  
Boas finanças! 💸✨



# Deploy gratuito: Render + Neon

O serviço do Render usa o `Dockerfile` deste repositório, ativa o perfil `prod` e verifica a aplicação em `/api/health`. As variáveis de banco e CORS são solicitadas na criação; o Render gera `JWT_SECRET` automaticamente.

## Preparar o banco no Neon

1. Crie um projeto PostgreSQL no [Neon](https://neon.com/).
2. Na tela de conexão, selecione Java/JDBC e copie os dados da conexão. A URL deve começar com `jdbc:postgresql://` e exigir SSL (`sslmode=require`).
3. Guarde o nome do usuário e a senha exibidos pelo Neon.

## Criar o serviço no Render

1. Envie este repositório para um provedor Git conectado ao Render.
2. No Render, crie um **Blueprint** a partir do repositório e confirme o serviço definido em `render.yaml`.
3. Quando solicitado, informe:
   - `DB_URL`: URL JDBC do Neon;
   - `DB_USER` e `DB_PASS`: credenciais do Neon;
   - `CORS_ALLOWED_ORIGINS`: origem pública do frontend, sem barra final. Para mais de uma origem, separe por vírgulas.
4. Aguarde o deploy. O Render executa as migrações Flyway durante a inicialização.
5. Teste `https://<seu-servico>.onrender.com/api/health`.

Não publique credenciais no repositório. O plano gratuito do Render suspende o serviço após 15 minutos sem tráfego; a primeira requisição após a suspensão pode demorar cerca de um minuto. O Neon gratuito também suspende o banco após inatividade, então a primeira conexão pode ter atraso.

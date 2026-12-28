$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path "deploy/certs" | Out-Null
openssl req -x509 -nodes -days 365 -newkey rsa:2048 `
  -keyout "deploy/certs/tls.key" `
  -out "deploy/certs/tls.crt" `
  -subj "/CN=localhost"

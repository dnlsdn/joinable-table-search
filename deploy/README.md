# Online demo

The demo page of `jts serve` on the full index, online at
**https://joinable-table-search.denmarkeast.cloudapp.azure.com** (decided by the group on
11 Dec 2026, so that the demo opens from a link on any laptop; the local server of
`docs/demo.md` stays as the backup).

Two containers (`compose.yaml`), both on the host network: `jts serve` answers only on
127.0.0.1:8080 (as `DemoServer` does on a laptop), Caddy is the only service reachable from
outside (ports 80 and 443) and gets and renews a free Let's Encrypt certificate by itself. The
image (`Dockerfile`) builds `target/jts.jar` with Maven, downloads `tables.tar.gz` from the Mentor
repository, checks its SHA-256 (the one in `README.md`) and builds `index/full` with `jts index`
while the image is built; the archive is not kept. Same code and same archive as on our laptops,
so the same index (2,297,528 columns, 24,892,563 postings) and the same answers.

## Where it runs

An Azure virtual machine of Daniel's Azure for Students credit (no credit card), separate from
the one of homework 4: Standard_B2als_v2 (2 vCPU, 4 GB of RAM), Ubuntu 24.04, 30 GB Standard SSD,
region Denmark East, 2 GB swap. About 40 dollars a month of credit with disk and public address;
it can be switched off after the presentation (`az vm deallocate -g jts -n jts`: the address and
the disk stay, only the disk is charged) and on again before the exam (`az vm start -g jts -n jts`).

## Steps (done on 11 Dec 2026)

1. Machine (Azure CLI, after `az login`):

   ```bash
   az group create -n jts -l denmarkeast
   az vm create -g jts -n jts --image Canonical:ubuntu-24_04-lts:server:latest \
     --size Standard_B2als_v2 --admin-username ubuntu --ssh-key-values ~/.ssh/jts_azure.pub \
     --public-ip-sku Standard --public-ip-address-dns-name joinable-table-search \
     --storage-sku StandardSSD_LRS --os-disk-size-gb 30 --nsg-rule SSH
   az vm open-port -g jts -n jts --port 80,443 --priority 1010
   ```

2. On the machine: 2 GB swap, then `sudo apt-get install -y docker.io docker-compose-v2`.
3. The code, from a laptop with the repository (only the files in git, no data):
   `git ls-files | tar -czf - -T - | ssh ubuntu@<host> "mkdir -p jts && tar -xzf - -C jts"`.
4. Build and start (the first time about 10 minutes: Maven, 1 GB download, index):

   ```bash
   cd jts
   sudo DOMAIN=joinable-table-search.denmarkeast.cloudapp.azure.com docker compose -f deploy/compose.yaml up -d --build
   ```

5. Check: `sudo docker compose -f deploy/compose.yaml logs app` shows "Index index/full opened",
   then open the address.

To update after a change of the code: copy the files again and repeat step 4.

If the change does not touch reader, normalizer or index layout (e.g. the look of the pages), keep
the index and replace only the program (a minute, no download; done on 13 Dec 2026). After step 3:

```bash
cd jts
sudo docker tag deploy-app:latest deploy-app:previous
sudo docker build -f deploy/Dockerfile.code -t deploy-app:latest .
sudo DOMAIN=joinable-table-search.denmarkeast.cloudapp.azure.com docker compose -f deploy/compose.yaml up -d --no-build
```

To go back: tag `deploy-app:previous` as `deploy-app:latest` and repeat the last command.

## Before the presentation

Open the four backup links of `docs/demo.md` once with the online address instead of
`http://localhost:8080` (warm-up: the first query after a start is slower). Times online are
those of the server plus the network; the times on the slides were measured on our laptops.

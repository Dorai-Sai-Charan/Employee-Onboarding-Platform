# Jenkins + Docker Hub + kind — Step-by-Step Setup (auth-service)

Everything below runs **inside your WSL distro** (no Docker Desktop, no Windows-side
tools). Commands assume a Debian/Ubuntu-based WSL distro (the default). If yours is
different, swap `apt-get` for your distro's package manager.

Files already created and waiting for you in the repo:
- `auth-service/Dockerfile`, `auth-service/Jenkinsfile`, `auth-service/k8s/deployment.yaml`, `auth-service/k8s/service.yaml`
- `platform/kind-cluster.yaml`, `platform/namespace.yaml`, `platform/secrets.yaml`, `platform/mysql.yaml`, `platform/setup.sh`

Nothing in this list has been executed yet — this guide runs all of it.

---

## 0. Flow recap

```
git push (personal GitHub repo)
   -> Jenkins (pollSCM, WSL) -> mvn build/test -> docker build
   -> docker push (Docker Hub)
   -> kubectl apply (kind cluster, WSL) -> pod pulls new image from Docker Hub
   -> curl / port-forward to see it running
```

---

## 1. Enable systemd in WSL (needed for clean Docker + Jenkins services)

Check your WSL version from **Windows PowerShell**:
```powershell
wsl -l -v
```
It must say version `2`. Then inside WSL, edit `/etc/wsl.conf`:
```bash
sudo tee -a /etc/wsl.conf > /dev/null <<'EOF'
[boot]
systemd=true
EOF
```
Back in **Windows PowerShell**, restart WSL:
```powershell
wsl --shutdown
```
Reopen your WSL terminal.

---

## 2. Install Docker Engine (native, no Docker Desktop)

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl gnupg
sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
sudo chmod a+r /etc/apt/keyrings/docker.gpg
echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo "$VERSION_CODENAME") stable" | \
  sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin

sudo systemctl enable --now docker
sudo usermod -aG docker "$USER"
```
Log out of WSL and back in (group membership needs a fresh shell), then verify:
```bash
docker run hello-world
```

---

## 3. Install kubectl and kind

```bash
# kubectl
curl -LO "https://dl.k8s.io/release/$(curl -L -s https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
chmod +x kubectl
sudo mv kubectl /usr/local/bin/

# kind
curl -Lo ./kind https://kind.sigs.k8s.io/dl/latest/kind-linux-amd64
chmod +x ./kind
sudo mv ./kind /usr/local/bin/kind

kubectl version --client
kind version
```

---

## 4. Install Java 17, Maven, git

```bash
sudo apt-get install -y openjdk-17-jdk maven git
mvn -v
```

---

## 5. Create a Docker Hub account + access token

1. Sign up / log in at hub.docker.com.
2. Account Settings -> **Security** -> **New Access Token** -> scope: Read & Write.
3. Copy the token now (shown once) — you'll use it as the "password" both for
   `docker login` and for the Jenkins credential in step 9. Do **not** use your
   real account password anywhere in this flow.

---

## 6. Bootstrap the kind cluster (one-time)

From the repo, in WSL (note: your project lives under `/mnt/c/...` since it's on
the Windows filesystem — that's fine, just slower I/O than a native WSL path):

```bash
cd "/mnt/c/Users/dorai/OneDrive/Documents/Publicis_Sapient/Employee Onboarding Platform/platform"
chmod +x setup.sh
./setup.sh
```
This will:
- create the single-node kind cluster (`eop-kind`)
- create the `eop` namespace, `mysql-secret` / `eop-shared-secrets`
- deploy MySQL as a StatefulSet and wait for it to be ready
- prompt you once for your Docker Hub username + access token to create the `dockerhub-pull-secret`

Verify:
```bash
kubectl get nodes
kubectl get pods -n eop
# should show mysql-0   1/1   Running
```

---

## 7. Install Jenkins (native, in WSL)

```bash
sudo apt-get install -y fontconfig
curl -fsSL https://pkg.jenkins.io/debian-stable/jenkins.io-2023.key | sudo tee \
  /usr/share/keyrings/jenkins-keyring.asc > /dev/null
echo "deb [signed-by=/usr/share/keyrings/jenkins-keyring.asc] \
  https://pkg.jenkins.io/debian-stable binary/" | sudo tee \
  /etc/apt/sources.list.d/jenkins.list > /dev/null
sudo apt-get update
sudo apt-get install -y jenkins

# Jenkins needs to run `docker` and `kubectl` directly, so give it the same
# group access and let it inherit your kubeconfig.
sudo usermod -aG docker jenkins
sudo mkdir -p /var/lib/jenkins/.kube
sudo cp "$HOME/.kube/config" /var/lib/jenkins/.kube/config
sudo chown -R jenkins:jenkins /var/lib/jenkins/.kube

sudo systemctl enable --now jenkins
sudo systemctl restart jenkins   # picks up the docker group membership
```

Jenkins listens on port 8080. WSL2 forwards listening TCP ports automatically, so
open **`http://localhost:8080`** from your normal Windows browser.

Get the initial admin password:
```bash
sudo cat /var/lib/jenkins/secrets/initialAdminPassword
```
Paste it into the browser, choose **Install suggested plugins**, then create your
admin user when prompted.

---

## 8. Configure Jenkins tools & credentials

**Tools** (Manage Jenkins -> Tools):
- Under JDK installations, add one named `jdk17` pointing at `/usr/lib/jvm/java-17-openjdk-amd64` (or check `readlink -f $(which java)` for the exact path), OR just leave Jenkins to use the JDK already on PATH — since Jenkins runs directly on your WSL host (not a container), it already has `java`, `mvn`, `docker`, `kubectl` on PATH with no extra config.

**Credentials** (Manage Jenkins -> Credentials -> System -> Global credentials -> Add Credentials):
- Kind: **Username with password**
- Username: your Docker Hub username
- Password: the Docker Hub access token from step 5
- ID: `dockerhub-credentials` (must match exactly — the Jenkinsfile references this ID)

If your GitHub repo is private, also add a second credential:
- Kind: **Username with password** (username = GitHub username, password = a GitHub
  Personal Access Token with `repo` scope), or **SSH Username with private key** if
  you prefer SSH remotes.

---

## 9. Push auth-service to its own GitHub repo

```bash
cd "/mnt/c/Users/dorai/OneDrive/Documents/Publicis_Sapient/Employee Onboarding Platform/auth-service"
git init
git add .
git commit -m "Initial auth-service with Docker + Jenkins + k8s"
git branch -M main
git remote add origin https://github.com/<your-username>/auth-service.git
git push -u origin main
```
(Create the empty `auth-service` repo on github.com first, or via `gh repo create auth-service --private --source=. --push` if you have the GitHub CLI authenticated.)

Before pushing (or as a follow-up commit), edit `auth-service/Jenkinsfile` and
replace:
```groovy
DOCKERHUB_USER = 'CHANGE_ME_DOCKERHUB_USERNAME'
```
with your real Docker Hub username, then commit and push that change.

---

## 10. Create the Jenkins Pipeline job

In the Jenkins UI:
1. **New Item** -> name it `auth-service` -> type **Pipeline** -> OK.
2. Under **Build Triggers**, nothing to check here — `pollSCM` is already declared
   inside the Jenkinsfile itself.
3. Under **Pipeline**:
   - Definition: **Pipeline script from SCM**
   - SCM: **Git**
   - Repository URL: `https://github.com/<your-username>/auth-service.git`
   - Credentials: select the one you added in step 8 (only needed if the repo is private)
   - Branch Specifier: `*/main`
   - Script Path: `Jenkinsfile`
4. **Save**.

---

## 11. Run the first build

`pollSCM` only fires on its own schedule going forward — kick off the very first
build manually: open the `auth-service` job -> **Build Now**.

Watch it in **Console Output**. You should see, in order:
`Checkout` -> `Build & Test` (mvn) -> `Docker Build` -> `Push to Docker Hub` -> `Deploy to kind`.

---

## 12. Verify each part actually happened

**Image pushed to Docker Hub:**
Go to `https://hub.docker.com/r/<your-username>/auth-service/tags` — you should see
tag `1` (the Jenkins `BUILD_NUMBER`) and `latest`.

**Pod running in kind:**
```bash
kubectl get pods -n eop
kubectl get deployment auth-service -n eop
kubectl logs deployment/auth-service -n eop
```
Expect `auth-service-xxxxxxxxxx-xxxxx   1/1   Running`.

**Talk to it** (auth-service has no NodePort — it's internal, so use port-forward):
```bash
kubectl port-forward svc/auth-service 8081:8081 -n eop
# in another terminal:
curl http://localhost:8081/actuator/health
```
Should return `{"status":"UP"}`.

---

## 13. Prove continuous delivery: make a change and watch it roll out

```bash
cd "/mnt/c/Users/dorai/OneDrive/Documents/Publicis_Sapient/Employee Onboarding Platform/auth-service"
# edit any file, e.g. touch a comment in AuthController.java
git add -A
git commit -m "Test change to trigger pipeline"
git push
```
Within 5 minutes (the `pollSCM('H/5 * * * *')` schedule) Jenkins detects the commit
and runs automatically — or click **Build Now** to force it immediately. Confirm:
```bash
kubectl rollout history deployment/auth-service -n eop
kubectl get pods -n eop   # new pod, new BUILD_NUMBER tag in `kubectl describe`
```

---

## Troubleshooting

| Symptom | Likely cause / fix |
|---|---|
| `docker: permission denied` in Jenkins console | `jenkins` user isn't in the `docker` group yet, or the service wasn't restarted after `usermod`. Re-run `sudo systemctl restart jenkins`. |
| `kubectl` not found / `connection refused` in Deploy stage | Jenkins doesn't have `/var/lib/jenkins/.kube/config`, or it's stale. Re-copy it from step 7. |
| Pod stuck `ImagePullBackOff` | `DOCKERHUB_USER` placeholder wasn't replaced in the Jenkinsfile, the image/tag doesn't exist on Docker Hub, or `dockerhub-pull-secret` is missing — re-run `platform/setup.sh`. |
| Pod `CrashLoopBackOff` | Check `kubectl logs`. Most likely MySQL wasn't ready — confirm `mysql-0` is `Running` (step 6) before the first deploy. |
| `http://localhost:8080` unreachable from Windows browser | Confirm `wsl -l -v` shows version 2 and Jenkins is actually listening: `sudo systemctl status jenkins` inside WSL. |
| Build never triggers automatically | `pollSCM` only starts working *after* the first manual build registers the trigger with Jenkins — always do one **Build Now** first. |

---

## What's next

This guide covers `auth-service` only. Repeating it for the other 6 services +
client is the same recipe: copy the Dockerfile/Jenkinsfile/k8s pattern, adjust
ports and env vars per service, push to its own repo, create its own Jenkins job.

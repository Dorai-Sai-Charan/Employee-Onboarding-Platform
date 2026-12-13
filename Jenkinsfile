pipeline {
  agent any
  parameters { string(name: 'DOCKERHUB_NAMESPACE', defaultValue: 'set-in-jenkins', description: 'Docker Hub namespace/repository owner') }
  environment { NAMESPACE = 'eop'; IMAGE_TAG = "${env.BUILD_NUMBER}-${env.GIT_COMMIT?.take(7) ?: 'local'}" }
  options { timestamps(); timeout(time: 60, unit: 'MINUTES'); disableConcurrentBuilds(); buildDiscarder(logRotator(numToKeepStr: '10')) }
  stages {
    stage('Checkout') { steps { checkout scm } }
    stage('Secret Scan') { steps { sh 'gitleaks detect --source . --no-git --exit-code 1' } }
    stage('Java Build and Test') { steps { script { ['auth-service','employee-service','workflow-service','eureka-server','config-server','api-gateway'].each { service -> dir(service) { sh 'mvn -B clean test' } } } } post { always { junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml' } } }
    stage('Node and Frontend Validation') { steps { dir('audit-service') { sh 'npm ci && npm test' }; dir('client') { sh 'npm ci && npm run lint && npm run build' } } }
    stage('Docker Build and Push') { steps { withCredentials([usernamePassword(credentialsId: 'dockerhub-credentials', usernameVariable: 'DOCKER_USER', passwordVariable: 'DOCKER_PASS')]) { script { ['auth-service','employee-service','workflow-service','eureka-server','config-server','api-gateway','audit-service','client'].each { service -> dir(service) { sh """set -eu
              IMAGE=\"\$DOCKER_USER/${service}:\${IMAGE_TAG}\"
              echo \"\$DOCKER_PASS\" | docker login --username \"\$DOCKER_USER\" --password-stdin
              docker build -t \"\$IMAGE\" .
              docker push \"\$IMAGE\"
              docker logout >/dev/null 2>&1 || true
            """ } } } } } }
    stage('Deploy and Verify') { when { expression { return env.DEPLOY_TO_K8S == 'true' } } steps { sh './scripts/deploy-k8s.sh' } }
  }
  post { always { sh 'docker image prune -f >/dev/null 2>&1 || true'; cleanWs() } }
}

# Cloud Checkup

An AI agent that reviews an AWS account against five practices from my AWS Community Day talk,
[*From On-Prem to Cloud: Practical Lessons Learnt After Migration*:](https://ik-builds-dev.netlify.app/blog/on-prem-to-cloud-lessons/)

1. Apply least privilege
2. Build with CloudFormation
3. Use CloudWatch from day 1
4. Automate your backups and test them
5. Build in cost governance and FinOps

Ask it a question in plain English, such as *"Which IAM policies have wildcard permissions?"*. It runs
read-only AWS checks and explains what it finds.

<img width="719" height="373" alt="Screenshot 2026-12-21 at 9 13 20 PM" src="https://github.com/user-attachments/assets/34ed1bdf-260c-4ab9-88b1-269229e535fa" />


Follow the build on [ikbuilds.dev](https://ikbuilds.dev).

## How it works

```
You (web UI)
   │
   ▼
agent  ── Spring Boot + Spring AI 2.1 ──► Amazon Bedrock (Claude Sonnet 4.6)
   │
   │  MCP over Streamable HTTP (POST /mcp)
   ▼
tools  ── Spring Boot MCP server ──► your AWS account (read-only API calls)
```

| Module | What it does |
| --- | --- |
| `agent` | Web UI and `POST /api/ask`. Sends your question to Claude with the tools from the `tools` service. |
| `tools` | MCP server. Each AWS check is a method annotated with `@McpTool`. |

### Checks

| Lesson | Tool | Status |
| --- | --- | --- |
| Least privilege | `find_wildcard_iam_policies` | Done |
| CloudFormation | Stacks that have drifted | Planned |
| CloudWatch | `find_log_groups_without_retention` | Done |
| Tested backups | Resources not in a backup plan | Planned |
| FinOps | Resources missing required tags | Planned |

## Requirements

- JDK 25. If it isn't installed, Gradle downloads it for you [Foojay toolchain resolver](https://github.com/ik2478/cloud-checkup/blob/main/settings.gradle.kts#L3).
- An AWS account with access to Claude Sonnet 4.6 in Amazon Bedrock.
- For Kubernetes: Docker, Helm, and a local cluster (kind, k3d, Docker Desktop or Rancher Desktop).

## Build and test

```bash
./gradlew build
```

## Run locally (no Kubernetes)

Use an AWS profile that can call Bedrock, read IAM policies and describe CloudWatch log groups. This script starts both services, waits
for each one to be ready, and stops both when you press Ctrl+C:

```bash
AWS_PROFILE=my-profile scripts/run-local.sh
```

Logs go to `build/run-logs/`. To start the services by hand instead, use two terminals:

```bash
# Terminal 1: the MCP tools server on :8081
AWS_PROFILE=my-profile AWS_REGION=us-east-1 ./gradlew :tools:bootRun

# Terminal 2: the agent on :8080
AWS_PROFILE=my-profile AWS_REGION=us-east-1 ./gradlew :agent:bootRun
```

Open http://localhost:8080 and ask a question.

<img width="1000" height="564" alt="Screenshot 2026-12-18 at 8 34 33 PM" src="https://github.com/user-attachments/assets/bf949417-6276-496a-b8de-283bd82874c6" />


Settings you can change with environment variables:

| Variable | Default | Used by |
| --- | --- | --- |
| `AWS_REGION` | `us-east-1` | agent (Bedrock region) |
| `BEDROCK_MODEL_ID` | `global.anthropic.claude-sonnet-4-6` | agent |
| `TOOLS_URL` | `http://localhost:8081` | agent |

Check the exact model or inference profile ID in the Bedrock console before your first run.

## Run on a local Kubernetes cluster

```bash
# 1. Build the images
docker build --build-arg MODULE=tools -t cloud-checkup-tools:dev .
docker build --build-arg MODULE=agent -t cloud-checkup-agent:dev .

# 2. Load them into the cluster (kind example)
kind load docker-image cloud-checkup-tools:dev cloud-checkup-agent:dev

Other local clusters:
- k3d: run k3d image import cloud-checkup-tools:dev cloud-checkup-agent:dev instead.
- Docker Desktop: skip this step, because the cluster uses your local Docker images directly.
- Rancher Desktop: skip it if Rancher uses the dockerd (moby) engine. With containerd, build the images with nerdctl --namespace k8s.io build instead.

# 3. Give the pods AWS credentials. Use a dedicated IAM user with only the two policies in deploy/iam/.
kubectl create secret generic aws-credentials \
  --from-literal=AWS_ACCESS_KEY_ID=... \
  --from-literal=AWS_SECRET_ACCESS_KEY=...

# 4. Install
helm install cloud-checkup charts/cloud-checkup -f charts/cloud-checkup/values-local.yaml

# 5. Open the UI
kubectl port-forward svc/cloud-checkup-agent 8080:80
```

On a local cluster both pods share one set of credentials. On EKS, each pod gets its own role.

## Run on Amazon EKS

On EKS the pods get credentials from **EKS Pod Identity**, so you store no access keys.
Each pod runs as its own ServiceAccount, and Pod Identity links each ServiceAccount to its own IAM role:

| ServiceAccount | IAM policy | Can do |
| --- | --- | --- |
| `cloud-checkup-agent` | `cloud-checkup-agent-bedrock` | Call Claude Sonnet 4.6 on Bedrock |
| `cloud-checkup-tools` | `cloud-checkup-tools-readonly` | Read customer managed IAM policies and CloudWatch log group settings |

You need the AWS CLI, `eksctl`, `kubectl`, Helm and Docker. Set these once per terminal session.
Every command below uses them.

```bash
export CLUSTER=cloud-checkup-dev
export REGION=us-east-1
export ACCOUNT=123456789012          # your 12-digit account ID, no hyphens
export REGISTRY=$ACCOUNT.dkr.ecr.$REGION.amazonaws.com
```

### 1. Create the cluster

```bash
eksctl create cluster --name $CLUSTER --region $REGION --tags project=cloud-checkup
```

This takes about 15 minutes. AWS bills the control plane by the hour, so delete the cluster when you finish
(step 7).

Confirm:

```bash
kubectl get nodes -L kubernetes.io/arch    # nodes are Ready; note the arch (amd64 or arm64)
```

### 2. Create the IAM policies

Run this once per account, with a profile that can create IAM policies.

```bash
# Tools: read-only access to IAM policies
aws iam create-policy \
  --policy-name cloud-checkup-tools-readonly \
  --policy-document file://deploy/iam/tools-readonly-policy.json \
  --tags Key=project,Value=cloud-checkup

# Agent: invoke Claude on Bedrock. Fill in your account ID on a temporary copy,
# so the file in the repo stays generic.
sed "s/ACCOUNT_ID/$ACCOUNT/" deploy/iam/agent-bedrock-policy.json > /tmp/agent-bedrock-policy.json
aws iam create-policy \
  --policy-name cloud-checkup-agent-bedrock \
  --policy-document file:///tmp/agent-bedrock-policy.json \
  --tags Key=project,Value=cloud-checkup
```

Confirm:

```bash
aws iam list-policies --scope Local \
  --query "Policies[?starts_with(PolicyName, 'cloud-checkup')].[PolicyName,Arn]" \
  --output table
```

You should see both policies. Also turn on access to Claude Sonnet 4.6 in the Bedrock console
(**Model access**) for your Region. Without it, Bedrock calls fail even with the right policy.

To change a policy later, for example after adding a check, upload a new version:

```bash
aws iam create-policy-version \
  --policy-arn arn:aws:iam::$ACCOUNT:policy/cloud-checkup-tools-readonly \
  --policy-document file://deploy/iam/tools-readonly-policy.json \
  --set-as-default
```

### 3. Set up Pod Identity

Install the Pod Identity agent (once per cluster), then link each ServiceAccount to its own role.
eksctl creates the IAM role for you through a CloudFormation stack.

```bash
eksctl create addon --cluster $CLUSTER --name eks-pod-identity-agent

eksctl create podidentityassociation --cluster $CLUSTER --namespace default \
  --service-account-name cloud-checkup-tools \
  --permission-policy-arns arn:aws:iam::$ACCOUNT:policy/cloud-checkup-tools-readonly

eksctl create podidentityassociation --cluster $CLUSTER --namespace default \
  --service-account-name cloud-checkup-agent \
  --permission-policy-arns arn:aws:iam::$ACCOUNT:policy/cloud-checkup-agent-bedrock
```

The ServiceAccounts don't have to exist yet. The Helm chart creates them in step 5.

Confirm:

```bash
# The add-on is ACTIVE
eksctl get addon --cluster $CLUSTER

# Two rows: cloud-checkup-agent and cloud-checkup-tools, each with its own ROLE ARN
eksctl get podidentityassociation --cluster $CLUSTER --namespace default

# Each role has the right policy (role name = last part of the ROLE ARN above)
aws iam list-attached-role-policies --role-name <role-name>
```

Check that a pod gets the role. This command starts a throwaway pod with the agent's ServiceAccount:

```bash
kubectl run awscli-test --rm -it --restart=Never \
  --image=amazon/aws-cli \
  --overrides='{"spec":{"serviceAccountName":"cloud-checkup-agent"}}' \
  -- sts get-caller-identity
```

The `Arn` should name the agent's role. Repeat with `cloud-checkup-tools`. The ServiceAccount must exist
first, so run this after step 5, or create it with `kubectl create serviceaccount <name>`. If Helm later
complains that it already exists, delete it and run the install again.

If `create podidentityassociation` fails with `AlreadyExistsException: Stack [...] already exists`, an
earlier attempt left its CloudFormation stack behind. Delete the stack and run the command again:

```bash
aws cloudformation delete-stack --stack-name eksctl-$CLUSTER-podidentityrole-default-cloud-checkup-agent
aws cloudformation wait stack-delete-complete --stack-name eksctl-$CLUSTER-podidentityrole-default-cloud-checkup-agent
```

### 4. Build the images and push them to ECR

```bash
# Repositories (once per account and Region)
aws ecr create-repository --repository-name cloud-checkup-agent --region $REGION --tags Key=project,Value=cloud-checkup
aws ecr create-repository --repository-name cloud-checkup-tools --region $REGION --tags Key=project,Value=cloud-checkup

# Log Docker in to ECR
aws ecr get-login-password --region $REGION | docker login --username AWS --password-stdin $REGISTRY

# Build for the nodes' CPU type. From an Apple Silicon Mac to x86 nodes, use linux/amd64.
# For Graviton (arm64) nodes, use linux/arm64.
docker build --platform linux/amd64 --build-arg MODULE=tools -t $REGISTRY/cloud-checkup-tools:dev .
docker build --platform linux/amd64 --build-arg MODULE=agent -t $REGISTRY/cloud-checkup-agent:dev .

docker push $REGISTRY/cloud-checkup-tools:dev
docker push $REGISTRY/cloud-checkup-agent:dev
```

Docker runs the Gradle stage on your machine's own CPU and builds only the small runtime stage for the
target, so a cross-platform build stays fast.

Confirm (each should show `[["dev"]]`):

```bash
aws ecr describe-images --repository-name cloud-checkup-agent --region $REGION --query 'imageDetails[].imageTags'
aws ecr describe-images --repository-name cloud-checkup-tools --region $REGION --query 'imageDetails[].imageTags'
```

`RepositoryNotFoundException` means the repository doesn't exist in that Region. Check `--region`.

### 5. Install the chart

```bash
helm install cloud-checkup charts/cloud-checkup \
  --set aws.region=$REGION \
  --set agent.image.repository=$REGISTRY/cloud-checkup-agent \
  --set tools.image.repository=$REGISTRY/cloud-checkup-tools
```

To change values later, run the same command with `helm upgrade` instead of `helm install`.

### 6. Test it

Work through these in order. Each step checks one layer, so when a step fails you know where to look.

**a. The pods are running.** Both should be `1/1 Running` within about a minute.

```bash
kubectl get pods -w
```

| Status | Likely cause | Fix |
| --- | --- | --- |
| `ImagePullBackOff` | The image path or tag doesn't match what's in ECR | `kubectl describe pod <name>` shows the image it tried. Compare with step 4. |
| `CrashLoopBackOff` and `exec format error` in the logs | The image was built for the wrong CPU type | Rebuild with the right `--platform`, push, then `kubectl rollout restart deployment` |
| `CrashLoopBackOff` (other) | The app fails at startup | `kubectl logs deploy/cloud-checkup-agent` (or `-tools`) |
| `0/1 Running` for a long time | Still starting, or the health check fails | Wait a minute, then check the logs |

**b. The pods have their AWS roles.** Each command should print `AWS_CONTAINER_CREDENTIALS_FULL_URI`
and `AWS_CONTAINER_AUTHORIZATION_TOKEN_FILE`.

```bash
kubectl exec deploy/cloud-checkup-tools -- env | grep AWS_CONTAINER
kubectl exec deploy/cloud-checkup-agent -- env | grep AWS_CONTAINER
```

If they're missing, the pods started before the associations existed. Restart them:

```bash
kubectl rollout restart deployment cloud-checkup-agent cloud-checkup-tools
```

**c. The agent connected to the tools server.** You should see no connection errors to
`cloud-checkup-tools:8081`.

```bash
kubectl logs deploy/cloud-checkup-agent | grep -i -E "mcp|error|exception"
```

**d. Ask a question.** This tests the whole chain: UI → agent → Bedrock → MCP tools server → IAM API.

```bash
kubectl port-forward svc/cloud-checkup-agent 8080:80
```

Open http://localhost:8080 and ask *"Which IAM policies have wildcard permissions?"*. Or, from a second
terminal:

```bash
curl -s -X POST http://localhost:8080/api/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"Which IAM policies have wildcard permissions?"}'
```

A good answer says how many policies it scanned and lists any wildcard findings, or says it found none.
To prove the check works, create a test policy with `"Action": "*"`, ask again, check that
it's listed, then delete the policy.

To test the log retention check, create a log group with no retention, ask *"Which log groups have no retention?"*,
check that it's listed, then delete it:

```bash
aws logs create-log-group --log-group-name /cloud-checkup/test --region $REGION
aws logs delete-log-group --log-group-name /cloud-checkup/test --region $REGION
```

| Error | Meaning |
| --- | --- |
| `AccessDeniedException` mentioning Bedrock | The agent role can't call the model. Check the agent policy and Bedrock **Model access**. |
| An answer that mentions `AccessDenied` for IAM | The tools role is missing `cloud-checkup-tools-readonly`. |
| An answer that mentions `AccessDenied` for `logs:DescribeLogGroups` | The tools policy is an older version. Update it from `deploy/iam/tools-readonly-policy.json` (see step 2). |
| `ValidationException` or model not found | Wrong model ID or Region. Check `agent.bedrockModelId` and `aws.region`. |

To see what's happening while you ask:

```bash
kubectl logs -f deploy/cloud-checkup-agent
kubectl logs -f deploy/cloud-checkup-tools
```

**e. Only the agent can reach the tools server (optional).** From a throwaway pod, this request should
**time out**:

```bash
kubectl run nettest --rm -it --restart=Never --image=curlimages/curl -- \
  curl -s -m 5 http://cloud-checkup-tools:8081/actuator/health
```

If it returns `{"status":"UP"}`, your cluster isn't enforcing NetworkPolicy. Turn it on in the VPC CNI add-on:

```bash
aws eks update-addon --cluster-name $CLUSTER --addon-name vpc-cni \
  --configuration-values '{"enableNetworkPolicy":"true"}'
```

### 7. Clean up

```bash
helm uninstall cloud-checkup
eksctl delete cluster --name $CLUSTER --region $REGION
```

Deleting the cluster also removes the Pod Identity associations and their roles. The IAM policies cost
nothing, so keep them for next time. ECR storage costs a few cents a month. When you finish with the project:

```bash
aws ecr delete-repository --repository-name cloud-checkup-agent --region $REGION --force
aws ecr delete-repository --repository-name cloud-checkup-tools --region $REGION --force
```

## Cost

- **Bedrock:** the agent caps each answer at 1,500 output tokens (`max-tokens` in `agent/src/main/resources/application.yml`).
- **EKS:** AWS bills the control plane per hour per cluster. Create the cluster when you need it and delete it after.
- Set an **AWS Budgets** alert on the account before you start. (Lesson 5.)

## Security notes

- Every AWS call is read-only. The tools role can't change anything.
- The MCP endpoint has no authentication. The Helm chart keeps it on a ClusterIP service and adds a
  NetworkPolicy so only the agent pods can reach it. Your cluster's CNI must enforce NetworkPolicy.
- The agent UI has no login. Keep its service private (`ClusterIP` + `kubectl port-forward`). Anyone who can
  reach it can spend your Bedrock budget and read the findings.

## Adding a check

1. Add a class in `tools/src/main/java/.../tools/` with a method annotated `@McpTool`.
2. Add the IAM actions it needs to `deploy/iam/tools-readonly-policy.json`.
3. Add a row to the checks table above.

Restart the agent to load the new tool. You don't change any agent code.

## License

[Apache License 2.0](LICENSE)

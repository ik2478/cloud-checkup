{{- define "cloud-checkup.labels" -}}
app.kubernetes.io/part-of: cloud-checkup
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ .Chart.Name }}-{{ .Chart.Version }}
{{- end }}

{{- define "cloud-checkup.awsEnv" -}}
- name: AWS_REGION
  value: {{ .Values.aws.region | quote }}
{{- end }}

{{- define "cloud-checkup.awsEnvFrom" -}}
{{- if .Values.aws.credentialsSecret }}
envFrom:
  - secretRef:
      name: {{ .Values.aws.credentialsSecret }}
{{- end }}
{{- end }}

{{- define "cloud-checkup.securityContext" -}}
securityContext:
  runAsNonRoot: true
  allowPrivilegeEscalation: false
  readOnlyRootFilesystem: true
  capabilities:
    drop: ["ALL"]
{{- end }}

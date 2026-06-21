{{- define "collaborative-file-editor.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "collaborative-file-editor.labels" -}}
app.kubernetes.io/name: {{ include "collaborative-file-editor.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end }}

{{- define "service.fullname" -}}
{{- printf "%s-%s" .Release.Name .serviceName | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "healthcommerce.fullname" -}}
{{- if .Values.fullnameOverride -}}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" -}}
{{- else -}}
{{- printf "%s-%s" .Release.Name .Chart.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}
{{- end -}}

{{- define "healthcommerce.serviceName" -}}
{{- printf "%s" .name | trunc 63 | trimSuffix "-" -}}
{{- end -}}


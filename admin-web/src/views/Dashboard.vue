<template>
  <div class="dashboard">
    <div class="page-header">
      <div>
        <h2 class="page-title">运营与 AI 质量分析看板</h2>
        <p class="page-subtitle">实时聚合对话量、Token 成本、RAG 命中率、Tool 稳定性与工单闭环率</p>
      </div>
      <div style="display: flex; gap: 10px; align-items: center">
        <el-radio-group v-model="days" size="small" @change="loadAll">
          <el-radio-button :value="7">近 7 天</el-radio-button>
          <el-radio-button :value="30">近 30 天</el-radio-button>
        </el-radio-group>
        <el-button size="small" type="primary" plain @click="loadAll">刷新</el-button>
      </div>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">总对话次数</div>
        <div class="kpi-val tabular">{{ overview.totalCalls }}</div>
        <div class="kpi-sub tabular">今日 {{ overview.todayCalls }} · 活跃用户 {{ overview.activeUsers }}</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Token 消耗 / 预估成本</div>
        <div class="kpi-val tabular">{{ formatNum(overview.totalTokens) }}</div>
        <div class="kpi-sub tabular">¥{{ overview.estimatedCostYuan }}（P {{ formatNum(overview.promptTokens) }} / C {{ formatNum(overview.completionTokens) }}）</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">RAG 检索命中率</div>
        <div class="kpi-val tabular" style="color: #2563eb">{{ rag.hitRate }}%</div>
        <div class="kpi-sub tabular">拒答率 {{ rag.refusalRate }}% · 满意度 {{ rag.satisfactionRate }}%</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Agent 工具成功率</div>
        <div class="kpi-val tabular" style="color: #059669">{{ tools.overallSuccessRate }}%</div>
        <div class="kpi-sub tabular">总调用 {{ tools.totalToolCalls }} 次</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">平均首字延迟 (TTFT)</div>
        <div class="kpi-val tabular">{{ overview.avgTtftMs }} ms</div>
        <div class="kpi-sub tabular">平均总耗时 {{ overview.avgTotalMs }} ms</div>
      </div>
      <div class="kpi-card">
        <div class="kpi-label">Agent 自动建单占比</div>
        <div class="kpi-val tabular" style="color: #d97706">{{ overview.agentTicketRate }}%</div>
        <div class="kpi-sub tabular">{{ overview.agentTicketCount }} / {{ overview.ticketTotal }} 单 · 均闭环 {{ overview.avgResolveHours }}h</div>
      </div>
    </div>

    <div class="chart-row">
      <div class="page-card chart-box">
        <div class="chart-title">对话量与 Token 消耗趋势</div>
        <div ref="trendChartRef" class="chart-canvas"></div>
      </div>
      <div class="page-card chart-box">
        <div class="chart-title">模型供应商路由占比</div>
        <div ref="providerChartRef" class="chart-canvas"></div>
      </div>
    </div>

    <div class="chart-row">
      <div class="page-card chart-box">
        <div class="chart-title">Tool 调用分布与成功率</div>
        <div ref="toolChartRef" class="chart-canvas"></div>
      </div>
      <div class="page-card chart-box">
        <div class="chart-title">工单状态分布</div>
        <div ref="ticketChartRef" class="chart-canvas"></div>
      </div>
    </div>

    <div class="chart-row">
      <div class="page-card">
        <div class="chart-title">无答案高频提问 Top 10（待补齐知识库）</div>
        <el-table :data="rag.unansweredTop10" size="small" stripe empty-text="暂无未命中提问">
          <el-table-column type="index" label="#" width="50" />
          <el-table-column prop="question" label="提问摘要" show-overflow-tooltip />
          <el-table-column prop="count" label="次数" width="80" align="right" />
        </el-table>
      </div>
      <div class="page-card">
        <div class="chart-title">工具稳定性明细排行</div>
        <el-table :data="tools.tools" size="small" stripe empty-text="暂无工具调用">
          <el-table-column prop="toolName" label="工具名称" min-width="150" />
          <el-table-column prop="total" label="总数" width="64" align="right" />
          <el-table-column prop="successRate" label="成功率" width="80" align="right">
            <template #default="{ row }">{{ row.successRate }}%</template>
          </el-table-column>
          <el-table-column prop="avgDurationMs" label="均值耗时" width="90" align="right">
            <template #default="{ row }">{{ row.avgDurationMs }}ms</template>
          </el-table-column>
          <el-table-column label="异常/越权" width="90" align="right">
            <template #default="{ row }">{{ row.failed + row.timeout + row.denied }}</template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import * as echarts from 'echarts'
import request from '@/utils/request'

const days = ref(30)
const overview = reactive<any>({
  totalCalls: 0, todayCalls: 0, activeUsers: 0, totalTokens: 0, promptTokens: 0,
  completionTokens: 0, estimatedCostYuan: 0, avgTtftMs: 0, avgTotalMs: 0,
  agentTicketRate: 0, agentTicketCount: 0, ticketTotal: 0, avgResolveHours: 0,
  dailyTrend: [], providerDistribution: [], ticketStatusDistribution: []
})
const rag = reactive<any>({ hitRate: 0, refusalRate: 0, satisfactionRate: 0, unansweredTop10: [] })
const tools = reactive<any>({ totalToolCalls: 0, overallSuccessRate: 0, tools: [] })

const trendChartRef = ref<HTMLElement>()
const providerChartRef = ref<HTMLElement>()
const toolChartRef = ref<HTMLElement>()
const ticketChartRef = ref<HTMLElement>()
const charts: echarts.ECharts[] = []

function formatNum(v: number) {
  return (v || 0).toLocaleString('zh-CN')
}

function getChart(el?: HTMLElement) {
  if (!el) return null
  const existing = echarts.getInstanceByDom(el)
  if (existing) return existing
  const c = echarts.init(el)
  charts.push(c)
  return c
}

async function loadAll() {
  const [ov, rg, tl] = await Promise.all([
    request.get(`/api/stats/overview?days=${days.value}`),
    request.get('/api/stats/rag'),
    request.get('/api/stats/tools')
  ])
  Object.assign(overview, ov)
  Object.assign(rag, rg)
  Object.assign(tools, tl)
  await nextTick()
  renderCharts()
}

function renderCharts() {
  const c1 = getChart(trendChartRef.value)
  c1?.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['对话数', 'Token 消耗'] },
    grid: { left: 42, right: 48, top: 36, bottom: 28 },
    xAxis: { type: 'category', data: (overview.dailyTrend || []).map((d: any) => d.date.slice(5)) },
    yAxis: [{ type: 'value', name: '次' }, { type: 'value', name: 'Token' }],
    series: [
      { name: '对话数', type: 'line', smooth: true, data: (overview.dailyTrend || []).map((d: any) => d.calls), itemStyle: { color: '#2563eb' }, areaStyle: { color: 'rgba(37,99,235,0.08)' } },
      { name: 'Token 消耗', type: 'bar', yAxisIndex: 1, data: (overview.dailyTrend || []).map((d: any) => d.tokens), itemStyle: { color: '#93c5fd', borderRadius: [4, 4, 0, 0] } }
    ]
  })

  const c2 = getChart(providerChartRef.value)
  c2?.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0 },
    series: [{
      type: 'pie', radius: ['46%', '72%'],
      data: (overview.providerDistribution?.length ? overview.providerDistribution : [{ name: 'mock', value: 1 }]),
      color: ['#2563eb', '#10b981', '#f59e0b', '#6366f1']
    }]
  })

  const c3 = getChart(toolChartRef.value)
  c3?.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 130, right: 24, top: 18, bottom: 28 },
    xAxis: { type: 'value' },
    yAxis: { type: 'category', data: (tools.tools || []).map((t: any) => t.toolName) },
    series: [
      { name: '成功', type: 'bar', stack: 's', data: (tools.tools || []).map((t: any) => t.success), itemStyle: { color: '#10b981' } },
      { name: '异常/越权', type: 'bar', stack: 's', data: (tools.tools || []).map((t: any) => t.failed + t.timeout + t.denied), itemStyle: { color: '#ef4444' } }
    ]
  })

  const c4 = getChart(ticketChartRef.value)
  const labelMap: Record<string, string> = { OPEN: '待处理', IN_PROGRESS: '处理中', RESOLVED: '已解决', CLOSED: '已关闭' }
  c4?.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 42, right: 24, top: 24, bottom: 28 },
    xAxis: { type: 'category', data: (overview.ticketStatusDistribution || []).map((t: any) => labelMap[t.name] || t.name) },
    yAxis: { type: 'value', minInterval: 1 },
    series: [{
      type: 'bar', barWidth: 36,
      data: (overview.ticketStatusDistribution || []).map((t: any) => t.value),
      itemStyle: { color: '#3b82f6', borderRadius: [6, 6, 0, 0] }
    }]
  })
}

const onResize = () => charts.forEach((c) => c.resize())
onMounted(() => {
  loadAll()
  window.addEventListener('resize', onResize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  charts.forEach((c) => c.dispose())
})
</script>

<style scoped>
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
}
.kpi-card {
  background: #fff;
  border: 1px solid #e5eaf2;
  border-radius: 10px;
  padding: 16px 18px;
}
.kpi-label {
  font-size: 13px;
  color: #64748b;
}
.kpi-val {
  font-size: 26px;
  font-weight: 700;
  color: #0f172a;
  margin: 6px 0 4px;
}
.kpi-sub {
  font-size: 12px;
  color: #94a3b8;
}
.chart-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}
.chart-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 10px;
  color: #0f172a;
}
.chart-canvas {
  width: 100%;
  height: 250px;
}
@media (max-width: 1100px) {
  .kpi-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .chart-row { grid-template-columns: 1fr; }
}
</style>

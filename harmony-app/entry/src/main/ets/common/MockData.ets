import {
  CitationItem,
  KbItem,
  SessionItem,
  TicketItem,
  TicketLogItem,
  UserInfo
} from './Models';

/**
 * 离线预览演示数据（仅用于 DevEco Studio Previewer 无需启动后端时直观体验界面）
 * 正式联调时在登录页关闭「演示预览」并填入真实后端地址即可
 */
export class MockData {
  static createDemoUser(): UserInfo {
    return {
      id: '3',
      username: 'employee',
      nickname: '演示员工',
      email: 'demo@kbplatform.local',
      roleIds: ['3'],
      roleCodes: ['EMPLOYEE']
    };
  }

  static createKbs(): KbItem[] {
    return [
      {
        id: '1',
        kbCode: 'hr_admin',
        kbName: '员工制度与行政指南',
        description: '涵盖差旅报销、年假调休、VPN 办公与常用 IT FAQ（全员可见）',
        docCount: 2,
        status: 1
      }
    ];
  }

  static createTickets(): TicketItem[] {
    const logs1: TicketLogItem[] = [
      {
        id: '1',
        ticketNo: 'TK20261220001',
        action: 'CREATE',
        fromStatus: '',
        toStatus: 'OPEN',
        operatorName: '演示员工',
        remark: '由 AI Agent 自动创建工单',
        createdAt: '2026-12-20 10:12:00'
      },
      {
        id: '2',
        ticketNo: 'TK20261220001',
        action: 'ASSIGN',
        fromStatus: 'OPEN',
        toStatus: 'IN_PROGRESS',
        operatorName: '李主管',
        remark: '指派给 李主管（VPN 开通跟进）',
        createdAt: '2026-12-20 11:30:00'
      }
    ];

    return [
      {
        id: '1001',
        ticketNo: 'TK20261220001',
        title: '申请开通远程办公 VPN 权限',
        description: '因下周驻场支持项目，申请开通企业 VPN 访问研发测试环境。',
        category: 'IT_ACCESS',
        priority: 'HIGH',
        status: 'IN_PROGRESS',
        creatorName: '演示员工',
        assigneeName: '李主管',
        sourceType: 'AGENT',
        createdAt: '2026-12-20 10:12:00',
        updatedAt: '2026-12-20 11:30:00',
        logs: logs1
      },
      {
        id: '1002',
        ticketNo: 'TK20261220002',
        title: '三楼东区打印机频繁卡纸维修',
        description: 'A3 进纸盒连续卡纸 3 次，需要行政/IT 协助检查滚轮。',
        category: 'IT_SUPPORT',
        priority: 'MEDIUM',
        status: 'OPEN',
        creatorName: '演示员工',
        assigneeName: '',
        sourceType: 'MANUAL',
        createdAt: '2026-12-21 09:05:00',
        updatedAt: '2026-12-21 09:05:00',
        logs: []
      }
    ];
  }

  static createSessions(): SessionItem[] {
    return [
      {
        id: '5001',
        title: 'VPN 开通与报销咨询',
        kbId: '1',
        messageCount: 2,
        lastMessageAt: '2026-12-21 15:20:00'
      }
    ];
  }

  static getReplyForQuestion(question: string): DemoAnswer {
    if (question.indexOf('工单') >= 0 && (question.indexOf('提') >= 0 || question.indexOf('建') >= 0)) {
      return {
        toolName: 'create_ticket',
        toolStatus: 'SUCCESS',
        toolSummary: '已创建工单 TK20261229001',
        answer: '已为您自动创建业务工单：\n- 工单编号：TK20261229001\n- 标题：' + question + '\n- 分类 / 优先级：IT_SUPPORT / MEDIUM\n- 当前状态：OPEN',
        citations: []
      };
    }

    if (question.indexOf('指派') >= 0) {
      return {
        toolName: 'assign_ticket',
        toolStatus: 'DENIED',
        toolSummary: '当前角色无权调用工具: assign_ticket',
        answer: '当前账号角色无权执行该操作（仅限客服主管或管理员指派工单）。如需申请对应权限，请联系系统管理员。',
        citations: []
      };
    }

    if (question.indexOf('报销') >= 0 || question.indexOf('发票') >= 0) {
      const cites: CitationItem[] = [
        {
          index: 1,
          chunkId: '1101',
          kbId: '1',
          docId: '11',
          docName: '员工差旅与费用报销制度_2026.md',
          pageNo: 1,
          heading: '差旅报销提交时限与材料',
          snippet: '员工出差结束后需在 7 个工作日内登录财务系统发起报销申请。必备材料包括：电子增值税发票、交通行程单、酒店水单及审批通过的出差单。',
          score: 0.86
        }
      ];
      return {
        toolName: 'search_knowledge_base',
        toolStatus: 'SUCCESS',
        toolSummary: '命中 1 条切片（最高相关度 0.86）',
        answer: '根据企业知识库检索结果：\n\n1. 差旅报销提交时限与材料：出差结束后需在 7 个工作日内提交电子发票、交通行程单、酒店水单及出差审批单 [1]。\n\n如需人工核对，可以说“帮我提个工单”。',
        citations: cites
      };
    }

    if (question.indexOf('VPN') >= 0 || question.indexOf('vpn') >= 0) {
      const cites: CitationItem[] = [
        {
          index: 1,
          chunkId: '1201',
          kbId: '1',
          docId: '12',
          docName: '远程办公与VPN使用FAQ.md',
          pageNo: 1,
          heading: 'VPN 申请与开通流程',
          snippet: '员工远程办公前需提交「权限与账号」类型工单申请开通企业 VPN，IT 团队将在 1 个工作日内完成审批并邮件下发 WireGuard 配置。',
          score: 0.82
        }
      ];
      return {
        toolName: 'search_knowledge_base',
        toolStatus: 'SUCCESS',
        toolSummary: '命中 1 条切片（最高相关度 0.82）',
        answer: '远程办公 VPN 开通步骤如下：\n\n1. 提交「权限与账号」类型工单并注明使用周期与目标内网环境，IT 会在 1 个工作日内审批开通并下发 WireGuard 配置文件 [1]。',
        citations: cites
      };
    }

    return {
      toolName: 'search_knowledge_base',
      toolStatus: 'SUCCESS',
      toolSummary: '未命中达到阈值的知识切片',
      answer: '抱歉，当前权限范围内未检索到足够可靠的答案，为避免误导暂不臆测回复。\n\n您可以直接回复“帮我提个工单”，我将为您转交人工处理。',
      citations: []
    };
  }
}

export interface DemoAnswer {
  toolName: string;
  toolStatus: string;
  toolSummary: string;
  answer: string;
  citations: CitationItem[];
}

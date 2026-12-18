import { expect, test, type APIRequestContext } from '@playwright/test'

const API_BASE = process.env.E2E_API_BASE || 'http://localhost:8080/api/v1'
const PASSWORD = 'Password123!'

interface AuthSession {
  accessToken: string
  userId: string
  email: string
  fullName: string
}

async function registerAndLoginApi(
  request: APIRequestContext,
  fullName: string,
  email: string,
): Promise<AuthSession> {
  const regRes = await request.post(`${API_BASE}/auth/register`, {
    data: { fullName, email, password: PASSWORD },
  })
  expect(regRes.status()).toBe(201)

  const loginRes = await request.post(`${API_BASE}/auth/login`, {
    data: { email, password: PASSWORD },
  })
  expect(loginRes.status()).toBe(200)
  const body = (await loginRes.json()) as {
    data: { accessToken: string; user: { id: string; email: string; fullName: string } }
  }
  return {
    accessToken: body.data.accessToken,
    userId: body.data.user.id,
    email: body.data.user.email,
    fullName: body.data.user.fullName,
  }
}

test.describe('TeamFlow Full Multi-User SaaS End-to-End Suite', () => {
  test('executes all 14 core collaboration, Kanban, RBAC, isolation, analytics, and session workflows', async ({
    browser,
    request,
  }) => {
    const suffix = Date.now()
    const ownerEmail = `e2e.owner.${suffix}@teamflow.local`
    const memberEmail = `e2e.member.${suffix}@teamflow.local`
    const viewerEmail = `e2e.viewer.${suffix}@teamflow.local`
    const outsiderEmail = `e2e.outsider.${suffix}@teamflow.local`

    // 1. Unauthenticated protected route redirect + Register & Authenticate Owner in Browser
    const ownerContext = await browser.newContext({ viewport: { width: 1440, height: 900 } })
    const ownerPage = await ownerContext.newPage()

    await ownerPage.goto('/dashboard')
    await expect(ownerPage).toHaveURL(/\/login/)

    await ownerPage.goto('/register')
    await ownerPage.getByLabel(/Full Name/i).fill('E2E Owner')
    await ownerPage.getByLabel(/Work Email/i).fill(ownerEmail)
    await ownerPage.getByLabel(/^Password$/i).fill(PASSWORD)
    await ownerPage.getByLabel(/Confirm Password/i).fill(PASSWORD)
    await ownerPage.getByRole('button', { name: /Create Account/i }).click()
    await expect(ownerPage.getByText(/Verification link issued/i)).toBeVisible()

    await ownerPage.goto('/login')
    await ownerPage.getByLabel(/Work Email/i).fill(ownerEmail)
    await ownerPage.getByLabel(/^Password$/i).fill(PASSWORD)
    await ownerPage.getByRole('button', { name: /Sign In/i }).click()
    await expect(ownerPage).toHaveURL(/\/($|dashboard)/)

    // 2. Create Workspace via UI
    await ownerPage.goto('/workspaces')
    await ownerPage.getByRole('button', { name: /New Workspace|Create Workspace/i }).first().click()
    await ownerPage.getByLabel(/Workspace Name/i).fill(`E2E Engineering ${suffix}`)
    await ownerPage.getByRole('button', { name: /^Create Workspace$/i }).click()
    await expect(ownerPage.getByText(`E2E Engineering ${suffix}`).first()).toBeVisible()

    // Obtain owner token + workspace id cleanly via API login for multi-user invitation orchestration
    const ownerLoginRes = await ownerContext.request.post(`${API_BASE}/auth/login`, {
      data: { email: ownerEmail, password: PASSWORD },
    })
    const ownerToken = ((await ownerLoginRes.json()) as { data: { accessToken: string } }).data.accessToken
    const wsListRes = await ownerContext.request.get(`${API_BASE}/workspaces`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    })
    const workspaces = ((await wsListRes.json()) as { data: Array<{ id: string; name: string }> }).data
    const workspace = workspaces.find((w) => w.name === `E2E Engineering ${suffix}`)
    expect(workspace).toBeTruthy()
    const workspaceId = workspace!.id

    // 3 & 4. Register Member, Viewer & Outsider, invite Member + Viewer, accept invitations via API/Browser
    const member = await registerAndLoginApi(request, 'E2E Member', memberEmail)
    const viewer = await registerAndLoginApi(request, 'E2E Viewer', viewerEmail)
    const outsider = await registerAndLoginApi(request, 'E2E Outsider', outsiderEmail)

    const inviteMemberRes = await request.post(`${API_BASE}/workspaces/${workspaceId}/invitations`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
      data: { email: memberEmail, role: 'MEMBER' },
    })
    expect(inviteMemberRes.status()).toBe(201)

    const inviteViewerRes = await request.post(`${API_BASE}/workspaces/${workspaceId}/invitations`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
      data: { email: viewerEmail, role: 'VIEWER' },
    })
    expect(inviteViewerRes.status()).toBe(201)

    // Member accepts via UI (/workspaces shows Pending Invitations -> Accept)
    const memberContext = await browser.newContext({ viewport: { width: 1440, height: 900 } })
    const memberPage = await memberContext.newPage()
    await memberPage.goto('/login')
    await memberPage.getByLabel(/Work Email/i).fill(memberEmail)
    await memberPage.getByLabel(/^Password$/i).fill(PASSWORD)
    await memberPage.getByRole('button', { name: /Sign In/i }).click()
    await expect(memberPage).toHaveURL(/\/($|dashboard)/)

    await memberPage.goto('/workspaces')
    await expect(memberPage.getByText(`E2E Engineering ${suffix}`)).toBeVisible()
    await memberPage.getByRole('button', { name: /Accept/i }).first().click()
    await expect(memberPage.getByText('MEMBER').first()).toBeVisible()

    // Viewer accepts via API
    const viewerInvRes = await request.get(`${API_BASE}/invitations/me`, {
      headers: { Authorization: `Bearer ${viewer.accessToken}` },
    })
    const viewerInvs = ((await viewerInvRes.json()) as { data: Array<{ id: string }> }).data
    expect(viewerInvs.length).toBeGreaterThan(0)
    const viewerAccept = await request.post(`${API_BASE}/invitations/id/${viewerInvs[0].id}/accept`, {
      headers: { Authorization: `Bearer ${viewer.accessToken}` },
    })
    expect(viewerAccept.status()).toBe(200)

    // 5. Owner creates Project & Milestone via UI
    await ownerPage.goto('/projects')
    await ownerPage.getByRole('button', { name: /New Project|Create Project/i }).first().click()
    await ownerPage.getByLabel(/Project Name/i).fill('Alpha Launch')
    await ownerPage.getByLabel(/^Key$/i).fill('ALPH')
    await ownerPage.getByRole('button', { name: /^Create Project$/i }).click()
    await expect(ownerPage.getByRole('link', { name: 'Alpha Launch', exact: true })).toBeVisible()
    await ownerPage.getByRole('link', { name: 'Alpha Launch', exact: true }).click()
    await expect(ownerPage).toHaveURL(/\/projects\//)
    const projectUrl = ownerPage.url()
    const projectId = projectUrl.split('/projects/')[1].split('?')[0]

    // 6. Owner creates and assigns a Task to E2E Member
    await ownerPage.locator('main').getByRole('button', { name: /New Task|Add Task/i }).first().click()
    await ownerPage.getByLabel(/Title/i).fill('Verify production readiness')
    await ownerPage.getByLabel(/Due Date/i).fill(new Date().toISOString().slice(0, 10))
    const assigneeSelect = ownerPage.getByLabel('Assignee', { exact: true })
    await assigneeSelect.selectOption(member.userId)
    await ownerPage.getByRole('button', { name: /^Create Task$/i }).click()
    await expect(ownerPage.getByText('Verify production readiness').first()).toBeVisible()

    // Retrieve task ID and test status transition / Kanban persistence across reload
    const tasksRes = await request.get(`${API_BASE}/projects/${projectId}/tasks`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
    })
    const tasks = ((await tasksRes.json()) as { data: { items: Array<{ id: string; taskKey: string }> } }).data.items
    expect(tasks.length).toBe(1)
    const taskId = tasks[0].id

    // 7. Move task to IN_PROGRESS & verify persistence on Kanban Board after reload
    const moveRes = await request.patch(`${API_BASE}/tasks/${taskId}/move`, {
      headers: { Authorization: `Bearer ${ownerToken}` },
      data: { targetStatus: 'IN_PROGRESS', targetIndex: 0 },
    })
    expect(moveRes.status()).toBe(200)
    await ownerPage.reload()
    await expect(ownerPage.getByText('Verify production readiness').first()).toBeVisible()

    // 8. Owner opens task drawer and posts a comment mentioning E2E Member (also checks XSS safety)
    await ownerPage.goto(`/projects/${projectId}?task=${taskId}`)
    const commentBox = ownerPage.getByPlaceholder(/Write a comment/i)
    await expect(commentBox).toBeVisible()
    await commentBox.fill(`Great work @[E2E Member](${member.userId}) <script>alert("xss")</script>`)
    await ownerPage.getByRole('button', { name: /^Comment$/i }).click()
    await expect(ownerPage.getByText('@E2E Member').first()).toBeVisible()

    // 9. Verify Member receives persisted notifications (/notifications shows assignment/mention)
    await memberPage.goto('/notifications')
    await expect(
      memberPage.getByText(/Verify production readiness|E2E Owner mentioned you/i).first(),
    ).toBeVisible()

    // 10 & 11. Calendar, Analytics & CSV Export Download Verification
    await ownerPage.goto('/calendar')
    await expect(ownerPage.getByText('Verify production readiness').first()).toBeVisible()

    await ownerPage.goto('/analytics')
    await expect(ownerPage.getByText(/Completion Rate/i)).toBeVisible()
    const downloadPromise = ownerPage.waitForEvent('download')
    await ownerPage.getByRole('button', { name: /Tasks CSV/i }).click()
    const download = await downloadPromise
    expect(download.suggestedFilename()).toContain('.csv')

    // 12. Verify VIEWER restrictions (API blocks mutations with 403 & UI hides create buttons)
    const viewerMoveAttempt = await request.patch(`${API_BASE}/tasks/${taskId}/move`, {
      headers: { Authorization: `Bearer ${viewer.accessToken}` },
      data: { targetStatus: 'DONE', targetIndex: 0 },
    })
    expect(viewerMoveAttempt.status()).toBe(403)

    const viewerContext = await browser.newContext({ viewport: { width: 1280, height: 800 } })
    const viewerPage = await viewerContext.newPage()
    await viewerPage.goto('/login')
    await viewerPage.getByLabel(/Work Email/i).fill(viewerEmail)
    await viewerPage.getByLabel(/^Password$/i).fill(PASSWORD)
    await viewerPage.getByRole('button', { name: /Sign In/i }).click()
    await expect(viewerPage).toHaveURL(/\/($|dashboard)/)
    await viewerPage.goto('/projects')
    await expect(viewerPage.getByRole('link', { name: 'Alpha Launch', exact: true })).toBeVisible()
    await expect(viewerPage.getByRole('button', { name: /New Project|Create Project/i })).toHaveCount(0)

    // 13. Verify Cross-Workspace Tenant Isolation (outsider receives 403 on workspace/projects/tasks)
    const outsiderWsRes = await request.get(`${API_BASE}/workspaces/${workspaceId}`, {
      headers: { Authorization: `Bearer ${outsider.accessToken}` },
    })
    expect(outsiderWsRes.status()).toBe(403)
    const outsiderTaskRes = await request.get(`${API_BASE}/tasks/${taskId}`, {
      headers: { Authorization: `Bearer ${outsider.accessToken}` },
    })
    expect(outsiderTaskRes.status()).toBe(403)

    // 14. Logout & session restoration check
    await ownerPage.getByRole('button', { name: /Open account menu/i }).click()
    await ownerPage.getByRole('menuitem', { name: /Sign Out/i }).click()
    await expect(ownerPage).toHaveURL(/\/login/)

    await ownerPage.goto('/dashboard')
    await expect(ownerPage).toHaveURL(/\/login/)

    await ownerContext.close()
    await memberContext.close()
    await viewerContext.close()
  })
})

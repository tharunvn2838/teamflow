import { z } from 'zod'

export const createWorkspaceSchema = z.object({
  name: z
    .string()
    .trim()
    .min(2, 'Workspace name must be at least 2 characters')
    .max(120, 'Workspace name must not exceed 120 characters'),
  description: z
    .string()
    .trim()
    .max(1000, 'Description must not exceed 1000 characters')
    .optional(),
})

export const updateWorkspaceSchema = z.object({
  name: z
    .string()
    .trim()
    .min(2, 'Workspace name must be at least 2 characters')
    .max(120, 'Workspace name must not exceed 120 characters'),
  description: z
    .string()
    .trim()
    .max(1000, 'Description must not exceed 1000 characters')
    .optional(),
  defaultMemberRole: z.enum(['MEMBER', 'VIEWER']),
  allowMemberInvites: z.boolean(),
})

export const inviteMemberSchema = z.object({
  email: z.string().trim().email('Please enter a valid email address'),
  role: z.enum(['ADMIN', 'MEMBER', 'VIEWER']),
})

export type CreateWorkspaceFormValues = z.infer<typeof createWorkspaceSchema>
export type UpdateWorkspaceFormValues = z.infer<typeof updateWorkspaceSchema>
export type InviteMemberFormValues = z.infer<typeof inviteMemberSchema>

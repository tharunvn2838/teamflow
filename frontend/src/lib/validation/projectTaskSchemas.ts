import { z } from 'zod'

export const createProjectSchema = z.object({
  name: z
    .string()
    .trim()
    .min(2, 'Project name must be at least 2 characters')
    .max(120, 'Project name must not exceed 120 characters'),
  projectKey: z
    .string()
    .trim()
    .min(2, 'Project key must be 2–12 characters')
    .max(12, 'Project key must be 2–12 characters')
    .regex(
      /^[A-Za-z][A-Za-z0-9]{1,11}$/,
      'Key must start with a letter and use letters/numbers only',
    ),
  description: z.string().trim().max(2000).optional(),
  status: z.enum(['PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'ARCHIVED']),
  priority: z.enum(['LOW', 'MEDIUM', 'HIGH', 'URGENT']),
  leadId: z.string().optional(),
  startDate: z.string().optional(),
  dueDate: z.string().optional(),
})

export const updateProjectSchema = createProjectSchema.omit({ projectKey: true })

export const taskFormSchema = z.object({
  title: z
    .string()
    .trim()
    .min(2, 'Task title must be at least 2 characters')
    .max(200, 'Task title must not exceed 200 characters'),
  description: z.string().trim().max(5000).optional(),
  status: z.enum(['TODO', 'IN_PROGRESS', 'IN_REVIEW', 'DONE']),
  priority: z.enum(['LOW', 'MEDIUM', 'HIGH', 'URGENT']),
  assigneeId: z.string().optional(),
  dueDate: z.string().optional(),
  estimatedMinutes: z
    .string()
    .optional()
    .refine(
      (v) => !v || (!Number.isNaN(Number(v)) && Number(v) >= 0),
      'Estimated minutes must be 0 or greater',
    ),
})

export const labelFormSchema = z.object({
  name: z.string().trim().min(1, 'Label name is required').max(50),
  color: z.string().regex(/^#[0-9A-Fa-f]{6}$/, 'Color must be a hex code like #6366f1'),
})

export type CreateProjectFormValues = z.infer<typeof createProjectSchema>
export type UpdateProjectFormValues = z.infer<typeof updateProjectSchema>
export type TaskFormValues = z.infer<typeof taskFormSchema>
export type LabelFormValues = z.infer<typeof labelFormSchema>

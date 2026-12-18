import { Link } from 'react-router-dom'
import { ArrowLeft, Layers } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'

interface PhasePreviewPageProps {
  title: string
  phase: string
  description: string
}

export function PhasePreviewPage({ title, phase, description }: PhasePreviewPageProps) {
  return (
    <div className="mx-auto max-w-2xl py-8">
      <Card>
        <CardHeader>
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <Layers className="h-5 w-5 text-primary" />
              <CardTitle className="text-xl">{title}</CardTitle>
            </div>
            <Badge variant="secondary">{phase}</Badge>
          </div>
          <CardDescription>{description}</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <p className="text-sm text-muted-foreground">
            TeamFlow is being built strictly phase by phase. This route is wired into the
            application shell in Phase 1 and will connect to its live PostgreSQL-backed APIs in{' '}
            <strong>{phase}</strong>.
          </p>
          <Button asChild variant="outline" size="sm">
            <Link to="/">
              <ArrowLeft className="h-4 w-4" />
              Back to System Foundation
            </Link>
          </Button>
        </CardContent>
      </Card>
    </div>
  )
}

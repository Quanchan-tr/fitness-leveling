<?php

declare(strict_types=1);

namespace App\Console\Commands;

use Database\Seeders\DatabaseSeeder;
use Database\Seeders\ShowcaseDataSeeder;
use Illuminate\Console\Command;

class SeedDemoCommand extends Command
{
    protected $signature = 'app:seed-demo {--fresh : Drop all tables and re-run migrations before seeding}';

    protected $description = 'Seed reference datasets and complete 90-day demo data for local/staging (disabled in production).';

    public function handle(): int
    {
        if (app()->isProduction()) {
            $this->error('app:seed-demo is disabled in production.');
            return self::FAILURE;
        }

        if ($this->option('fresh')) {
            $this->info('Running migrate:fresh --force...');
            $this->call('migrate:fresh', ['--force' => true]);
        }

        $this->info('Seeding reference datasets and baseline accounts (DatabaseSeeder)...');
        $this->call('db:seed', [
            '--class' => DatabaseSeeder::class,
            '--force' => true,
        ]);

        $this->info('Seeding 90-day showcase & AI observability data (ShowcaseDataSeeder)...');
        $this->call('db:seed', [
            '--class' => ShowcaseDataSeeder::class,
            '--force' => true,
        ]);

        $this->newLine();
        $this->table(
            ['Account Type', 'Email', 'Password', 'Access'],
            [
                ['Demo Account', ShowcaseDataSeeder::DEMO_EMAIL, ShowcaseDataSeeder::DEMO_PASSWORD, 'User App + Admin Console (/admin)'],
                ['Default Admin', 'admin@fittrack.vn', 'Admin@123456', 'Admin Console (/admin)'],
            ]
        );
        $this->comment('To remove demo records without touching real data: php artisan app:clear-showcase-data');

        return self::SUCCESS;
    }
}

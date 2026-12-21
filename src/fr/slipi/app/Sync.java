package fr.slipi.app;

import android.app.job.*;

public final class Sync extends JobService {
    @Override public boolean onStartJob(JobParameters p){
        Store.worker.execute(()->{try{Store.get(this).sync();}finally{jobFinished(p,false);}});
        return true;
    }
    @Override public boolean onStopJob(JobParameters p){return true;}
}

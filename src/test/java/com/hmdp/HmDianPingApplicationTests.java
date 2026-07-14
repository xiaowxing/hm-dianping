package com.hmdp;

import com.hmdp.utils.RedisIdWorker;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@SpringBootTest
class HmDianPingApplicationTests {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private  RedisIdWorker redisIdWorker;


    @Test
    void testIDWorker() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(300);
        Set<Long> idSet = Collections.synchronizedSet(new HashSet<>());


        ThreadPoolExecutor es = new ThreadPoolExecutor(
                4,8,10, TimeUnit.SECONDS,new ArrayBlockingQueue<>(100));
        Runnable task = ()->{
          for(int i=0;i<100;i++){
              long vochouid = redisIdWorker.nextId("vochouid");
              idSet.add(vochouid);
              latch.countDown();
          };

        };

        long begintime = System.currentTimeMillis();
        for(int i=0;i<3;i++){
            es.submit(task);
        }
        latch.await();
        long endtime = System.currentTimeMillis();
        //关闭线程池
        es.shutdown();

        System.out.println("time = "+(endtime-begintime));
        System.out.println("实际生成的id个数:"+idSet.size());
    }
    @Test
    void test1(){

        int res=0;
        for(int i=2;i<=100;i++){
            if(checkpri(i)) {
                res += i;
            }
        }
        System.out.println("res:"+res);
    }
    boolean checkpri(int b){

        for(int i=2;i*i<=b;i++){
            //可以整除
            if(b%i==0){
                return  false;
            }
        }
        return true;
    }
    //  版本号1：3.2、版本号2: 3.02.1、版本号3: 03.02.01、版本号4: 3.2.1、版本号5: 3.20.1、版本号6: 3.2.0
    //说明：版本号2、版本号3、版本号4 3个版本号都是相等的
    //2个参数：参数1（版本号1）>参数2（版本号2）: 等于返回0，大于返回1，小于返回-1

    int check(String a,String b){
        char[]  = a.toCharArray();

    }



}

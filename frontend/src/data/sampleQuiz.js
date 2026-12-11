export const SAMPLE_QUIZ = {
  title: '9 PM Live Tech & World Trivia',
  questions: [
    {
      text: 'Which HTTP status code indicates a resource was successfully created?',
      options: ['200 OK', '201 Created', '204 No Content', '302 Found'],
      correctIndex: 1,
      timeLimitSeconds: 10
    },
    {
      text: 'In distributed systems, which Redis data structure gives O(log N) leaderboard rank lookups?',
      options: ['List', 'Hash', 'Sorted Set (ZSET)', 'HyperLogLog'],
      correctIndex: 2,
      timeLimitSeconds: 10
    },
    {
      text: 'Which protocol runs on top of WebSocket in Spring STOMP messaging?',
      options: ['STOMP', 'MQTT-SN', 'gRPC', 'FTP'],
      correctIndex: 0,
      timeLimitSeconds: 10
    },
    {
      text: 'What is the largest planet in our solar system?',
      options: ['Saturn', 'Neptune', 'Jupiter', 'Uranus'],
      correctIndex: 2,
      timeLimitSeconds: 10
    },
    {
      text: 'Which Java collection method atomically inserts a key only if absent?',
      options: ['HashMap.put', 'ConcurrentHashMap.putIfAbsent', 'ArrayList.add', 'TreeSet.ceiling'],
      correctIndex: 1,
      timeLimitSeconds: 10
    },
    {
      text: 'What does "p95 latency = 12 ms" mean?',
      options: [
        '95% of requests took 12 ms or less',
        '95 requests failed in 12 ms',
        'Average latency is 12 ms',
        'Only 5% of requests succeeded'
      ],
      correctIndex: 0,
      timeLimitSeconds: 10
    },
    {
      text: 'Which city hosted the 2024 Summer Olympics?',
      options: ['Tokyo', 'Los Angeles', 'Paris', 'London'],
      correctIndex: 2,
      timeLimitSeconds: 10
    },
    {
      text: 'Why do real-time quizzes broadcast an absolute server deadline instead of "10s from receipt"?',
      options: [
        'To save JSON bytes',
        'So every player sees the same cutoff regardless of network arrival delay',
        'Because browsers lack setTimeout',
        'To bypass CORS checks'
      ],
      correctIndex: 1,
      timeLimitSeconds: 10
    }
  ]
};
